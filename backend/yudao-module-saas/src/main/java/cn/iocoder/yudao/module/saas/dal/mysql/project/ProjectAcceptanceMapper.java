/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectAcceptanceDO;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Mapper
public interface ProjectAcceptanceMapper extends BaseMapperX<ProjectAcceptanceDO> {

    default PageResult<ProjectAcceptanceDO> selectPage(ProjectAcceptancePageReqVO reqVO,
                                                       Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        LambdaQueryWrapperX<ProjectAcceptanceDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(ProjectAcceptanceDO::getAcceptanceNo,
                        StringUtils.hasText(reqVO.getAcceptanceNo()) ? reqVO.getAcceptanceNo().trim() : null)
                .eqIfPresent(ProjectAcceptanceDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectAcceptanceDO::getStageName, reqVO.getStageName())
                .eqIfPresent(ProjectAcceptanceDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectAcceptanceDO::getCreateTime, reqVO.getCreateTime());
        applyProjectAnchorScope(wrapper, deptIds, ownerId, selfOnly);
        // 单号里带日期，按 id 倒序等价于按创建时间倒序，且走主键
        wrapper.orderByDesc(ProjectAcceptanceDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 项目锚点部门范围条件；SELF 按经办人 operator_id 收窄；无范围 → 1=0 安全空集 */
    static void applyProjectAnchorScope(LambdaQueryWrapperX<ProjectAcceptanceDO> wrapper,
                                        Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        if (selfOnly) {
            wrapper.eq(ProjectAcceptanceDO::getOperatorId, ownerId);
            return;
        }
        if (deptIds == null) {
            return; // 超管：不限部门
        }
        if (deptIds.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        String in = deptIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        wrapper.apply("project_id IN (SELECT id FROM prj_project WHERE deleted = 0 AND dept_id IN (" + in + "))");
    }

    /**
     * 「有效」验收单：草稿 / 待确认 / 已通过。
     *
     * 与唯一索引 uk_biz_acceptance_stage 的 WHERE 条件必须完全一致 ——
     * 这里多算一种状态，就会出现「业务说没重复、索引却报冲突」的鬼故事。
     */
    default List<ProjectAcceptanceDO> selectEffectiveList(Long projectId, String stageName, Long excludeId) {
        LambdaQueryWrapperX<ProjectAcceptanceDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectAcceptanceDO::getId, ProjectAcceptanceDO::getAcceptanceNo,
                ProjectAcceptanceDO::getStatus);
        wrapper.eq(ProjectAcceptanceDO::getProjectId, projectId)
                .eq(ProjectAcceptanceDO::getStageName, stageName)
                .in(ProjectAcceptanceDO::getStatus, List.of(1, 2, 3));
        if (excludeId != null) {
            wrapper.ne(ProjectAcceptanceDO::getId, excludeId);
        }
        return selectList(wrapper);
    }

    /**
     * 取当天已用的最大单号（生成下一个序号）
     *
     * 前缀匹配 + 倒序 + LIMIT 1，不数总行数（历史单越多越容易撞号）。
     * FOR UPDATE 只锁得住「已提交的当天最后一行」，挡不住两个事务互相看不见对方未提交的新行，
     * 真正兜底的是 uk_biz_acceptance_no 唯一索引 + Service 里的短事务重试。
     */
    default ProjectAcceptanceDO selectLastByNoPrefix(String prefix) {
        LambdaQueryWrapperX<ProjectAcceptanceDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectAcceptanceDO::getId, ProjectAcceptanceDO::getAcceptanceNo);
        wrapper.likeRight(ProjectAcceptanceDO::getAcceptanceNo, prefix);
        wrapper.orderByDesc(ProjectAcceptanceDO::getAcceptanceNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<ProjectAcceptanceDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

}
