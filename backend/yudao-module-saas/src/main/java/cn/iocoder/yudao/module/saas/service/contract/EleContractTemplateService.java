/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractFieldDef;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateUploadRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractTemplateDO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 合同模板 Service
 *
 * 模板 = 一份 PDF + 一组「在哪儿写什么」的坐标定义。PDF 是形状，fields 是填空规则。
 */
public interface EleContractTemplateService {

    PageResult<EleContractTemplateDO> getTemplatePage(EleContractTemplatePageReqVO reqVO);

    EleContractTemplateDO getTemplate(Long id);

    Long createTemplate(EleContractTemplateSaveReqVO reqVO);

    void updateTemplate(EleContractTemplateSaveReqVO reqVO);

    void deleteTemplate(Long id);

    /**
     * 上传模板 PDF：校验是不是 PDF、能不能解析，并返回页数
     *
     * @param file 上传的 PDF
     * @return 文件地址 + 页数
     */
    EleContractTemplateUploadRespVO uploadPdf(MultipartFile file);

    /** 校验模板存在且启用（建合同 / 生成 PDF 前调） */
    EleContractTemplateDO validateTemplateEnabled(Long id);

    /**
     * 解析模板的字段定义（jsonb 字符串 → 对象）
     *
     * 脏数据（半截 JSON / null）返回空数组而不是抛异常：一份坏模板不该让整个列表 500，
     * 只要它不被选中用，就不影响别的合同。
     */
    List<ContractFieldDef> parseFields(String fieldsJson);

}
