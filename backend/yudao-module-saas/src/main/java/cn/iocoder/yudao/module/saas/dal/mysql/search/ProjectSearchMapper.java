/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.search;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 全局搜索 - 项目检索 Mapper（只读，部门范围走 {@link DeptScopeUtils}）。
 */
@Mapper
public interface ProjectSearchMapper extends BaseMapperX<ProjectDO> {

    default List<ProjectDO> searchByKeyword(String keyword, int limit) {
        LambdaQueryWrapperX<ProjectDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.and(w -> w.like(ProjectDO::getName, keyword)
                .or().like(ProjectDO::getProjectNo, keyword)
                .or().like(ProjectDO::getAddress, keyword));
        DeptScopeUtils.applyDeptScope(wrapper, ProjectDO::getDeptId, null);
        wrapper.orderByDesc(ProjectDO::getId);
        wrapper.last("LIMIT " + limit);
        return selectList(wrapper);
    }
}
