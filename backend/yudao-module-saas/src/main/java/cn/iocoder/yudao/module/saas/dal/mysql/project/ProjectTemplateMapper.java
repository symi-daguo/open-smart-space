/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplatePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTemplateDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProjectTemplateMapper extends BaseMapperX<ProjectTemplateDO> {

    default PageResult<ProjectTemplateDO> selectPage(TemplatePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectTemplateDO>()
                .likeIfPresent(ProjectTemplateDO::getName, reqVO.getName())
                .eqIfPresent(ProjectTemplateDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectTemplateDO::getId));
    }

    /** 表单下拉用：只要启用的模板 */
    default List<ProjectTemplateDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<ProjectTemplateDO>()
                .eqIfPresent(ProjectTemplateDO::getStatus, status)
                .orderByAsc(ProjectTemplateDO::getId));
    }
}
