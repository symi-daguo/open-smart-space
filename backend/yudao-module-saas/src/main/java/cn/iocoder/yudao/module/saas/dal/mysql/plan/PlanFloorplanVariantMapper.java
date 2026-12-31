/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanVariantDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanFloorplanVariantMapper extends BaseMapperX<PlanFloorplanVariantDO> {

    default List<PlanFloorplanVariantDO> selectListByFloorplanId(Long floorplanId) {
        return selectList(new LambdaQueryWrapperX<PlanFloorplanVariantDO>()
                .eq(PlanFloorplanVariantDO::getFloorplanId, floorplanId)
                .orderByAsc(PlanFloorplanVariantDO::getCreateTime));
    }

    default PlanFloorplanVariantDO selectByStyle(Long floorplanId, String style) {
        List<PlanFloorplanVariantDO> list = selectList(new LambdaQueryWrapperX<PlanFloorplanVariantDO>()
                .eq(PlanFloorplanVariantDO::getFloorplanId, floorplanId)
                .eq(PlanFloorplanVariantDO::getStyle, style)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }


    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanFloorplanVariantDO>()
                .eq(PlanFloorplanVariantDO::getPlanId, planId));
    }
}
