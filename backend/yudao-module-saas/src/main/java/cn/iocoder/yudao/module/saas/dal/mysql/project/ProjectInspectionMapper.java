/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectInspectionDO;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Mapper
public interface ProjectInspectionMapper extends BaseMapperX<ProjectInspectionDO> {

    default PageResult<ProjectInspectionDO> selectPage(ProjectInspectionPageReqVO reqVO,
                                                       Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        LambdaQueryWrapperX<ProjectInspectionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(ProjectInspectionDO::getInspectionNo,
                        StringUtils.hasText(reqVO.getInspectionNo()) ? reqVO.getInspectionNo().trim() : null)
                .eqIfPresent(ProjectInspectionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectInspectionDO::getType, reqVO.getType())
                .eqIfPresent(ProjectInspectionDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectInspectionDO::getCreateTime, reqVO.getCreateTime());
        applyProjectAnchorScope(wrapper, deptIds, ownerId, selfOnly);
        wrapper.orderByDesc(ProjectInspectionDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 项目锚点部门范围条件；SELF 按巡检人 inspector_id 收窄；无范围 → 1=0 安全空集 */
    static void applyProjectAnchorScope(LambdaQueryWrapperX<ProjectInspectionDO> wrapper,
                                        Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        if (selfOnly) {
            wrapper.eq(ProjectInspectionDO::getInspectorId, ownerId);
            return;
        }
        if (deptIds == null) {
            return;
        }
        if (deptIds.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        String in = deptIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        wrapper.apply("project_id IN (SELECT id FROM prj_project WHERE deleted = 0 AND dept_id IN (" + in + "))");
    }

    default ProjectInspectionDO selectLastByNoPrefix(String prefix) {
        LambdaQueryWrapperX<ProjectInspectionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectInspectionDO::getId, ProjectInspectionDO::getInspectionNo);
        wrapper.likeRight(ProjectInspectionDO::getInspectionNo, prefix);
        wrapper.orderByDesc(ProjectInspectionDO::getInspectionNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<ProjectInspectionDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

}
