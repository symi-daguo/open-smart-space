/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanWallDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanWallMapper extends BaseMapperX<PlanWallDO> {

    default List<PlanWallDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanWallDO>()
                .eq(PlanWallDO::getPlanId, planId)
                .orderByAsc(PlanWallDO::getSort)
                .orderByAsc(PlanWallDO::getId));
    }

    default List<PlanWallDO> selectListByFloorplanId(Long floorplanId) {
        return selectList(new LambdaQueryWrapperX<PlanWallDO>()
                .eq(PlanWallDO::getFloorplanId, floorplanId)
                .orderByAsc(PlanWallDO::getSort));
    }


    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanWallDO>()
                .eq(PlanWallDO::getPlanId, planId));
    }
}
