/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplateSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTemplateDO;
import jakarta.validation.Valid;

import java.util.List;

public interface ProjectTemplateService {

    Long createTemplate(@Valid TemplateSaveReqVO reqVO);

    void updateTemplate(@Valid TemplateSaveReqVO reqVO);

    void deleteTemplate(Long id);

    /** 获得模板；不存在返回 null */
    ProjectTemplateDO getTemplate(Long id);

    PageResult<ProjectTemplateDO> getTemplatePage(TemplatePageReqVO reqVO);

    /** 启用的模板列表，项目表单下拉用 */
    List<ProjectTemplateDO> getEnabledTemplateList();
}
