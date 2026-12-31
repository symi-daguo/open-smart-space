/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplateSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTemplateDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTemplateMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.*;

/**
 * 施工模板 Service 实现
 *
 * 模板是纯配置，没有状态机，所以这一层很薄：校验 JSON 形状 + CRUD。
 */
@Service
@Validated
@Slf4j
public class ProjectTemplateServiceImpl implements ProjectTemplateService {

    @Resource
    private ProjectTemplateMapper projectTemplateMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTemplate(TemplateSaveReqVO reqVO) {
        validateStages(reqVO.getStages());
        ProjectTemplateDO template = BeanUtils.toBean(reqVO, ProjectTemplateDO.class);
        template.setId(null);
        if (template.getStatus() == null) {
            template.setStatus(0);
        }
        projectTemplateMapper.insert(template);
        return template.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTemplate(TemplateSaveReqVO reqVO) {
        validateTemplateExists(reqVO.getId());
        validateStages(reqVO.getStages());
        ProjectTemplateDO updateObj = BeanUtils.toBean(reqVO, ProjectTemplateDO.class);
        projectTemplateMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTemplate(Long id) {
        validateTemplateExists(id);
        projectTemplateMapper.deleteById(id);
    }

    @Override
    public ProjectTemplateDO getTemplate(Long id) {
        return projectTemplateMapper.selectById(id);
    }

    @Override
    public PageResult<ProjectTemplateDO> getTemplatePage(TemplatePageReqVO reqVO) {
        return projectTemplateMapper.selectPage(reqVO);
    }

    @Override
    public List<ProjectTemplateDO> getEnabledTemplateList() {
        return projectTemplateMapper.selectListByStatus(0);
    }

    // ==================== 私有方法 ====================

    private void validateTemplateExists(Long id) {
        if (id == null || projectTemplateMapper.selectById(id) == null) {
            throw exception(PROJECT_TEMPLATE_NOT_EXISTS);
        }
    }

    /**
     * 校验 stages 是合法 JSON 数组且非空
     *
     * 只校验「形状」，不校验阶段名是否重复：模板允许同名阶段（不同楼栋两轮施工），
     * 但项目生成任务时会按 stage_name 去重，靠唯一索引兜底。
     */
    private void validateStages(String stages) {
        List<Object> nodes;
        try {
            nodes = JsonUtils.parseArray(stages, Object.class);
        } catch (Exception e) {
            throw exception(PROJECT_TEMPLATE_STAGES_INVALID);
        }
        if (nodes == null) {
            throw exception(PROJECT_TEMPLATE_STAGES_INVALID);
        }
        if (nodes.isEmpty()) {
            throw exception(PROJECT_TEMPLATE_STAGES_EMPTY);
        }
    }
}
