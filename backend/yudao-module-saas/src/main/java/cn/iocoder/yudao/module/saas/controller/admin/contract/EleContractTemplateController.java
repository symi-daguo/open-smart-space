/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateUploadRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractTemplateDO;
import cn.iocoder.yudao.module.saas.service.contract.EleContractTemplateService;
import tools.jackson.core.type.TypeReference;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.saas.service.contract.ContractFileStore;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 合同模板
 *
 * upload-pdf 是唯一一个真正收文件的接口（印章图、签名图都走 /infra/file/upload）：
 * 因为它不只是「存文件」，还要用 PDFBox 解析页数并把结果回给标注器 ——
 * 页数是模板的元数据，不能靠前端猜。
 */
@Tag(name = "管理后台 - 合同模板")
@RestController
@RequestMapping("/saas/contract/template")
@Validated
public class EleContractTemplateController {

    @Resource
    private EleContractTemplateService eleContractTemplateService;

    @Resource
    private ContractFileStore contractFileStore;

    @GetMapping("/page")
    @Operation(summary = "获得模板分页")
    @PreAuthorize("@ss.hasPermission('saas:contract:template:query')")
    public CommonResult<PageResult<EleContractTemplateRespVO>> getTemplatePage(
            @Valid EleContractTemplatePageReqVO reqVO) {
        PageResult<EleContractTemplateDO> page = eleContractTemplateService.getTemplatePage(reqVO);
        List<EleContractTemplateRespVO> list = page.getList().stream()
                .map(this::toRespVO).toList();
        return success(new PageResult<>(list, page.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "获得模板详情", description = "含字段定义数组与每页标注底图")
    @Parameter(name = "id", description = "模板编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:template:query')")
    public CommonResult<EleContractTemplateRespVO> getTemplate(@RequestParam("id") Long id) {
        return success(toRespVO(eleContractTemplateService.getTemplate(id)));
    }

    @PostMapping("/create")
    @Operation(summary = "创建模板")
    @PreAuthorize("@ss.hasPermission('saas:contract:template:create')")
    public CommonResult<Long> createTemplate(@Valid @RequestBody EleContractTemplateSaveReqVO reqVO) {
        return success(eleContractTemplateService.createTemplate(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改模板", description = "模板编号不可改：合同详情引用的是编号")
    @PreAuthorize("@ss.hasPermission('saas:contract:template:update')")
    public CommonResult<Boolean> updateTemplate(@Valid @RequestBody EleContractTemplateSaveReqVO reqVO) {
        eleContractTemplateService.updateTemplate(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除模板", description = "逻辑删除；已用该模板生成的合同不受影响")
    @Parameter(name = "id", description = "模板编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:template:delete')")
    public CommonResult<Boolean> deleteTemplate(@RequestParam("id") Long id) {
        eleContractTemplateService.deleteTemplate(id);
        return success(true);
    }

    @PostMapping("/upload-pdf")
    @Operation(summary = "上传模板 PDF",
            description = "校验：必须是 PDF（按内容魔数判断，不信扩展名）、能解析、页数 > 0；返回地址与页数")
    @Parameter(name = "file", description = "PDF 文件", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:template:create')")
    public CommonResult<EleContractTemplateUploadRespVO> uploadPdf(@RequestParam("file") MultipartFile file) {
        return success(eleContractTemplateService.uploadPdf(file));
    }

    // ==================== 私有 ====================

    private EleContractTemplateRespVO toRespVO(EleContractTemplateDO template) {
        EleContractTemplateRespVO vo = new EleContractTemplateRespVO();
        vo.setId(template.getId());
        vo.setName(template.getName());
        vo.setTemplateNo(template.getTemplateNo());
        vo.setPdfUrl(template.getPdfUrl());
        vo.setPageCount(template.getPageCount());
        // jsonb 在这里解码成对象：前端拿到的直接是数组，不用自己 JSON.parse
        vo.setFields(eleContractTemplateService.parseFields(template.getFieldsJson()));
        vo.setBaseImages(parseBaseImages(template.getBaseImagesJson()));
        vo.setDescription(template.getDescription());
        vo.setEnabled(template.getEnabled());
        vo.setCreateTime(template.getCreateTime());
        return vo;
    }

    private Map<String, String> parseBaseImages(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, String> map = JsonUtils.parseObject(json, new TypeReference<Map<String, String>>() {
            });
            return map == null ? Map.of() : map;
        } catch (Exception e) {
            // 底图只是标注时的参考，坏了不该让详情页 500
            return Map.of();
        }
    }


    @GetMapping("/pdf")
    @Operation(summary = "预览模板 PDF", description = "返回 inline PDF 流，供浏览器内直接预览")
    @Parameter(name = "id", description = "模板编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:template:query')")
    public void previewPdf(@RequestParam("id") Long id, HttpServletResponse response) throws IOException {
        // 为什么不让前端直接用 VO 里的 pdfUrl：
        // 那个地址是上传时写死的绝对 URL（实测存的是 http://127.0.0.1:48080/admin-api/infra/file/...），
        // 换台机器、换个域名就打不开；而且浏览器直接导航到接口不会带 Authorization 头，会 401。
        // 所以这里由后端按 infra_file 反查内容再以流的形式吐出来，前端用 blob 预览。
        EleContractTemplateDO template = eleContractTemplateService.getTemplate(id);
        byte[] content = contractFileStore.read(template.getPdfUrl());

        response.setContentType("application/pdf");
        // inline 而不是 attachment：查看模板不该变成「先下载再打开」
        response.setHeader("Content-Disposition",
                "inline;filename=" + HttpUtils.encodeUtf8(template.getName() + ".pdf"));
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
        response.getOutputStream().flush();
    }
}
