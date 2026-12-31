/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareReceiptDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PlanShareReceiptMapper extends BaseMapperX<PlanShareReceiptDO> {

    /** 某方案下的全部回执（新的在前） */
    default List<PlanShareReceiptDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .eq(PlanShareReceiptDO::getPlanId, planId)
                .orderByDesc(PlanShareReceiptDO::getCreateTime)
                .orderByDesc(PlanShareReceiptDO::getId));
    }

    /** 某条分享链接下的全部回执（新的在前） */
    default List<PlanShareReceiptDO> selectListByShareId(Long shareId) {
        return selectList(new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .eq(PlanShareReceiptDO::getShareId, shareId)
                .orderByDesc(PlanShareReceiptDO::getCreateTime)
                .orderByDesc(PlanShareReceiptDO::getId));
    }

    /** 多条分享链接的回执（管理端列表按分享 id 批量汇总，避免 N+1） */
    default List<PlanShareReceiptDO> selectListByShareIds(Collection<Long> shareIds) {
        if (shareIds == null || shareIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .in(PlanShareReceiptDO::getShareId, shareIds)
                .orderByDesc(PlanShareReceiptDO::getCreateTime)
                .orderByDesc(PlanShareReceiptDO::getId));
    }

    /** 多个方案下的全部回执（确认率统计用） */
    default List<PlanShareReceiptDO> selectListByPlanIds(Collection<Long> planIds) {
        if (planIds == null || planIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .in(PlanShareReceiptDO::getPlanId, planIds));
    }

    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .eq(PlanShareReceiptDO::getPlanId, planId));
    }
}