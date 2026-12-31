/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareActivityDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PlanShareActivityMapper extends BaseMapperX<PlanShareActivityDO> {

    /** 某方案下的活动时间线（新的在前） */
    default List<PlanShareActivityDO> selectListByPlanId(Long planId, int limit) {
        return selectList(new LambdaQueryWrapperX<PlanShareActivityDO>()
                .eq(PlanShareActivityDO::getPlanId, planId)
                .orderByDesc(PlanShareActivityDO::getCreateTime)
                .orderByDesc(PlanShareActivityDO::getId)
                .last("LIMIT " + limit));
    }

    /** 多个方案下的活动时间线（管理端按数据范围汇总，避免 N+1） */
    default List<PlanShareActivityDO> selectListByPlanIds(Collection<Long> planIds, int limit) {
        if (planIds == null || planIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PlanShareActivityDO>()
                .in(PlanShareActivityDO::getPlanId, planIds)
                .orderByDesc(PlanShareActivityDO::getCreateTime)
                .orderByDesc(PlanShareActivityDO::getId)
                .last("LIMIT " + limit));
    }

    /** 某条分享链接下的活动时间线（新的在前） */
    default List<PlanShareActivityDO> selectListByShareId(Long shareId, int limit) {
        return selectList(new LambdaQueryWrapperX<PlanShareActivityDO>()
                .eq(PlanShareActivityDO::getShareId, shareId)
                .orderByDesc(PlanShareActivityDO::getCreateTime)
                .orderByDesc(PlanShareActivityDO::getId)
                .last("LIMIT " + limit));
    }

    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanShareActivityDO>()
                .eq(PlanShareActivityDO::getPlanId, planId));
    }
}
