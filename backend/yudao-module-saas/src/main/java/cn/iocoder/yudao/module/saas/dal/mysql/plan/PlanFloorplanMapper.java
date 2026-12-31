/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanFloorplanMapper extends BaseMapperX<PlanFloorplanDO> {

    /**
     * 某方案的全部户型图，按楼层 + 排序号取。
     *
     * 不用 selectOne：设计器是「一次取全部图」的聚合读，这里只负责列表。
     */
    default List<PlanFloorplanDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanFloorplanDO>()
                .eq(PlanFloorplanDO::getPlanId, planId)
                .orderByAsc(PlanFloorplanDO::getFloorIndex)
                .orderByAsc(PlanFloorplanDO::getSort)
                .orderByAsc(PlanFloorplanDO::getId));
    }

    /**
     * 删除方案下的全部户型图（含底图记录）。
     *
     * 补这个方法的原因：删方案时原来只清了 plan_room / plan_item，
     * 户型图没删，于是删掉的方案会留下一串孤儿 plan_floorplan（带底图 URL）。
     * 这些孤儿不会被任何页面读到，但会一直占着存储引用，导出/统计时也容易误算。
     */
    default int deleteByPlanId(Long planId) {
        return delete(new LambdaQueryWrapperX<PlanFloorplanDO>()
                .eq(PlanFloorplanDO::getPlanId, planId));
    }
}
