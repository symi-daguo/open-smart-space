/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractFieldDef;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateUploadRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractTemplateDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractTemplateMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.TEMPLATE_DISABLED;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.TEMPLATE_FIELD_INVALID;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.TEMPLATE_PDF_EMPTY;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.TEMPLATE_PDF_INVALID;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.TEMPLATE_PDF_REQUIRED;

@Service
@Validated
@Slf4j
public class EleContractTemplateServiceImpl implements EleContractTemplateService {

    /** 模板编号前缀：MB（模板） */
    private static final String NO_PREFIX = "MB";
    private static final DateTimeFormatter NO_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    /** PDF 魔数，用来在「文件名叫 .pdf 但内容其实是 jpg」时挡住它 */
    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F'};
    private static final int MAGIC_SCAN_LIMIT = 1024;
    /** 单个模板 PDF 上限 30MB：再大就不是合同了，多半是扫描件凑数 */
    private static final long MAX_PDF_BYTES = 30L * 1024 * 1024;

    @Resource
    private EleContractTemplateMapper templateMapper;
    @Resource
    private ContractFileStore contractFileStore;
    @Resource
    private PdfContractEngine pdfContractEngine;

    @Override
    public PageResult<EleContractTemplateDO> getTemplatePage(EleContractTemplatePageReqVO reqVO) {
        return templateMapper.selectPage(reqVO);
    }

    @Override
    public EleContractTemplateDO getTemplate(Long id) {
        EleContractTemplateDO template = id == null ? null : templateMapper.selectById(id);
        if (template == null) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    @Override
    public Long createTemplate(EleContractTemplateSaveReqVO reqVO) {
        int pageCount = resolvePageCount(reqVO.getPdfUrl(), reqVO.getPageCount());
        validateFields(reqVO.getFields(), pageCount);

        EleContractTemplateDO template = new EleContractTemplateDO();
        template.setName(reqVO.getName().trim());
        // 编号不接受前端传值：模板编号是追溯锚点，让用户能填就会出现两个人填同一个
        template.setTemplateNo(generateTemplateNo());
        template.setPdfUrl(reqVO.getPdfUrl());
        template.setPageCount(pageCount);
        template.setFieldsJson(writeFields(reqVO.getFields()));
        template.setBaseImagesJson(writeBaseImages(reqVO.getBaseImages()));
        template.setDescription(reqVO.getDescription());
        template.setEnabled(reqVO.getEnabled() == null ? 1 : reqVO.getEnabled());
        templateMapper.insert(template);
        return template.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTemplate(EleContractTemplateSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }
        EleContractTemplateDO old = getTemplate(reqVO.getId());
        int pageCount = resolvePageCount(reqVO.getPdfUrl(), reqVO.getPageCount());
        validateFields(reqVO.getFields(), pageCount);

        EleContractTemplateDO updateObj = new EleContractTemplateDO();
        updateObj.setId(old.getId());
        updateObj.setName(reqVO.getName().trim());
        updateObj.setPdfUrl(reqVO.getPdfUrl());
        updateObj.setPageCount(pageCount);
        // 「不传 = 不改」：基本信息表单（TemplateForm）只提交 name/pdfUrl/pageCount/description，
        // 不带 fields/baseImages。之前这里无条件写，会把设计器里标好的填充位和底图
        // 清成 "[]" / "{}"（writeFields(null) 返回的是字符串 "[]" 不是 null，
        // updateById 照样落库），且旧值不可恢复 —— 改个模板名就丢全部标注。
        if (reqVO.getFields() != null) {
            updateObj.setFieldsJson(writeFields(reqVO.getFields()));
        }
        if (reqVO.getBaseImages() != null) {
            updateObj.setBaseImagesJson(writeBaseImages(reqVO.getBaseImages()));
        }
        updateObj.setDescription(reqVO.getDescription());
        updateObj.setEnabled(reqVO.getEnabled());
        // 模板编号不让改：合同详情里引用的是编号，改了历史合同就对不上模板
        templateMapper.updateById(updateObj);
    }

    @Override
    public void deleteTemplate(Long id) {
        getTemplate(id);
        // 逻辑删除。已用这个模板生成的合同不受影响（PDF 已经落成文件），
        // 但列表里不该再出现，避免有人拿被废弃的模板去签新合同
        templateMapper.deleteById(id);
    }

    @Override
    public EleContractTemplateUploadRespVO uploadPdf(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw exception(TEMPLATE_PDF_REQUIRED);
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            log.error("[uploadPdf][读取上传文件失败 name({})]", file.getOriginalFilename(), e);
            throw exception(TEMPLATE_PDF_INVALID);
        }
        if (content.length > MAX_PDF_BYTES) {
            throw exception(TEMPLATE_PDF_INVALID);
        }
        if (!looksLikePdf(content)) {
            // 只信文件内容不信扩展名：把 jpg 改名成 .pdf 上传，PDFBox 会在解析时抛
            // "Error: End-of-File, expected line"，报错栈完全看不出是「传错文件」
            throw exception(TEMPLATE_PDF_INVALID);
        }
        int pageCount;
        try {
            pageCount = pdfContractEngine.pageCount(content);
        } catch (ServiceException e) {
            throw exception(TEMPLATE_PDF_INVALID);
        }
        if (pageCount <= 0) {
            throw exception(TEMPLATE_PDF_EMPTY);
        }
        String url = contractFileStore.storePdf(content, buildPdfFileName(file.getOriginalFilename()));
        return new EleContractTemplateUploadRespVO(url, pageCount);
    }

    @Override
    public EleContractTemplateDO validateTemplateEnabled(Long id) {
        EleContractTemplateDO template = getTemplate(id);
        if (!Integer.valueOf(1).equals(template.getEnabled())) {
            throw exception(TEMPLATE_DISABLED, template.getName());
        }
        return template;
    }

    @Override
    public List<ContractFieldDef> parseFields(String fieldsJson) {
        if (!StringUtils.hasText(fieldsJson)) {
            return Collections.emptyList();
        }
        try {
            List<ContractFieldDef> fields = JsonUtils.parseArray(fieldsJson, ContractFieldDef.class);
            return fields == null ? Collections.emptyList() : fields;
        } catch (Exception e) {
            log.warn("[parseFields][模板字段定义解析失败，按空处理] json={}", fieldsJson, e);
            return Collections.emptyList();
        }
    }

    // ==================== 私有 ====================

    /**
     * 页数：前端给了就用前端给的，没给就现场解析
     *
     * 为什么还允许前端传：标注器保存时重复解析一次 30MB 的 PDF 没有意义，
     * 前端从 upload-pdf 已经拿到了页数。但一旦它没传（脚本调用 / 老数据），
     * 后端必须能自己算出来，否则 page_count 落 0，标注器会以为模板只有 0 页。
     */
    private int resolvePageCount(String pdfUrl, Integer provided) {
        if (provided != null && provided > 0) {
            return provided;
        }
        int count;
        try {
            count = pdfContractEngine.pageCount(contractFileStore.read(pdfUrl));
        } catch (ServiceException e) {
            // CONTRACT_FILE_MISSING / PDF_TEMPLATE_BROKEN 都归到「PDF 不可用」
            throw exception(TEMPLATE_PDF_INVALID);
        }
        if (count <= 0) {
            throw exception(TEMPLATE_PDF_EMPTY);
        }
        return count;
    }

    /** 字段定义校验：只做「能挡住渲染期崩溃」的那几条，坐标越界交给引擎降级处理 */
    private void validateFields(List<ContractFieldDef> fields, int pageCount) {
        if (fields == null || fields.isEmpty()) {
            return;
        }
        for (int i = 0; i < fields.size(); i++) {
            ContractFieldDef field = fields.get(i);
            if (field == null || !StringUtils.hasText(field.getKey())) {
                throw exception(TEMPLATE_FIELD_INVALID, i + 1);
            }
            if (field.getPage() != null && (field.getPage() < 1 || field.getPage() > pageCount)) {
                throw exception(TEMPLATE_FIELD_INVALID, i + 1);
            }
            if (field.getWidth() == null || field.getHeight() == null
                    || field.getWidth() <= 0 || field.getHeight() <= 0) {
                throw exception(TEMPLATE_FIELD_INVALID, i + 1);
            }
        }
    }

    private String writeFields(List<ContractFieldDef> fields) {
        return fields == null ? "[]" : JsonUtils.toJsonString(fields);
    }

    private String writeBaseImages(Map<String, String> baseImages) {
        return baseImages == null ? "{}" : JsonUtils.toJsonString(baseImages);
    }

    /**
     * 模板编号：MB + yyyyMMddHHmmss + 3 位随机
     *
     * 不用「当日序号」：模板一天建不了几个，为它维护一套取号重试不划算；
     * 时间戳到秒 + 3 位随机已经足够，真正兜底的是 uk_ele_template_no 唯一索引。
     */
    private String generateTemplateNo() {
        return NO_PREFIX + LocalDateTime.now().format(NO_TIME_FMT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    /** 在文件头 1KB 内找 %PDF：部分扫描仪导出的 PDF 前面带 BOM 或注释 */
    private boolean looksLikePdf(byte[] content) {
        int limit = Math.min(content.length - PDF_MAGIC.length, MAGIC_SCAN_LIMIT);
        for (int i = 0; i <= limit; i++) {
            boolean hit = true;
            for (int j = 0; j < PDF_MAGIC.length; j++) {
                if (content[i + j] != PDF_MAGIC[j]) {
                    hit = false;
                    break;
                }
            }
            if (hit) {
                return true;
            }
        }
        return false;
    }

    private String buildPdfFileName(String originalName) {
        String base = StringUtils.hasText(originalName) ? originalName : "template";
        base = base.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (base.length() > 60) {
            base = base.substring(base.length() - 60);
        }
        return base.toLowerCase().endsWith(".pdf") ? "tpl_" + base : "tpl_" + base + ".pdf";
    }

}
