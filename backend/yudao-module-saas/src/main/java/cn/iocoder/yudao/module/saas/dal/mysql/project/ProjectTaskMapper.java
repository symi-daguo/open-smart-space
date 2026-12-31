/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * 施工任务 Mapper
 *
 * 注意 prj_task 没有 deleted 列，delete(...) 是物理删除。
 * 项目删除时连带清任务，是这里唯一允许物理删除的场景（任务没有独立价值，
 * 留着会成为「项目没了但我的任务里还有活」的孤儿数据）。
 */
@Mapper
public interface ProjectTaskMapper extends BaseMapperX<ProjectTaskDO> {

    default List<ProjectTaskDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectTaskDO>()
                .eq(ProjectTaskDO::getProjectId, projectId)
                .orderByAsc(ProjectTaskDO::getStageSort)
                .orderByAsc(ProjectTaskDO::getActionSort));
    }

    /** 批量取多个项目的任务，用于分页列表里一次性算进度（避免 N+1） */
    default List<ProjectTaskDO> selectListByProjectIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ProjectTaskDO>()
                .in(ProjectTaskDO::getProjectId, projectIds));
    }

    /**
     * 我的待办：某个负责人手上还没完工的任务（跨项目）
     *
     * status < 2 就是「待开始 + 进行中」。已完成/已验收/已归档不该再出现在待办里，
     * 否则一天干完 40 条，待办列表还是 40 条，等于没有待办。
     */
    default List<ProjectTaskDO> selectListByOwnerIdAndUnfinished(Long ownerId) {
        return selectList(new LambdaQueryWrapperX<ProjectTaskDO>()
                .eq(ProjectTaskDO::getOwnerId, ownerId)
                .lt(ProjectTaskDO::getStatus, 2)
                .orderByAsc(ProjectTaskDO::getStageSort)
                .orderByAsc(ProjectTaskDO::getActionSort));
    }

    default int deleteByProjectId(Long projectId) {
        return delete(new LambdaQueryWrapperX<ProjectTaskDO>()
                .eq(ProjectTaskDO::getProjectId, projectId));
    }

    default int deleteByProjectIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return 0;
        }
        return delete(new LambdaQueryWrapperX<ProjectTaskDO>()
                .in(ProjectTaskDO::getProjectId, projectIds));
    }

    // ==================== 离职转移 ====================

    /**
     * 把某个负责人名下的施工任务整体换人，返回影响行数
     *
     * 只做一件事：owner_id 换人。状态、开始/完成时间都不动 ——
     * 换的是「这活谁干」，不是「活干到哪一步了」。
     *
     * 注意 prj_task 没有 deleted 列，所以条件里没有 deleted = 0；
     * tenant_id 由 tenant interceptor 在 SQL 层自动补。
     */
    default int updateOwnerId(Long fromUserId, Long toUserId) {
        if (fromUserId == null || toUserId == null) {
            return 0;
        }
        return update(null, new LambdaUpdateWrapper<ProjectTaskDO>()
                .eq(ProjectTaskDO::getOwnerId, fromUserId)
                .set(ProjectTaskDO::getOwnerId, toUserId));
    }

    /** 某负责人的任务总数（离职转移预览用，和 updateOwnerId 的 where 条件保持一致） */
    default Long selectCountByOwnerId(Long ownerId) {
        return selectCount(new LambdaQueryWrapperX<ProjectTaskDO>()
                .eq(ProjectTaskDO::getOwnerId, ownerId));
    }
}
