/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanOpeningDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanOpeningMapper extends BaseMapperX<PlanOpeningDO> {

    default List<PlanOpeningDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanOpeningDO>()
                .eq(PlanOpeningDO::getPlanId, planId)
                .orderByAsc(PlanOpeningDO::getWallId)
                .orderByAsc(PlanOpeningDO::getOffsetRatio));
    }

    default List<PlanOpeningDO> selectListByWallId(Long wallId) {
        return selectList(new LambdaQueryWrapperX<PlanOpeningDO>()
                .eq(PlanOpeningDO::getWallId, wallId)
                .orderByAsc(PlanOpeningDO::getOffsetRatio));
    }

    /** 删墙时把它的开口一起删掉 —— 留着会变成「挂在不存在墙上的孤儿」 */
    default void deleteByWallId(Long wallId) {
        delete(new LambdaQueryWrapperX<PlanOpeningDO>().eq(PlanOpeningDO::getWallId, wallId));
    }


    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanOpeningDO>()
                .eq(PlanOpeningDO::getPlanId, planId));
    }
}
