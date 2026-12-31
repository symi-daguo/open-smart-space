/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanRoomMapper extends BaseMapperX<PlanRoomDO> {

    default List<PlanRoomDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanRoomDO>()
                .eq(PlanRoomDO::getPlanId, planId)
                .orderByAsc(PlanRoomDO::getSort)
                .orderByAsc(PlanRoomDO::getId));
    }

    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanRoomDO>().eq(PlanRoomDO::getPlanId, planId));
    }

    /**
     * 某张户型图上的房间数 —— 删图前必须数一次，有房间就不能删，
     * 否则房间的 floorplan_id 会指向一张不存在的图（轮廓全部消失，且不可恢复）。
     */
    default Long selectCountByFloorplanId(Long floorplanId) {
        return selectCount(new LambdaQueryWrapperX<PlanRoomDO>()
                .eq(PlanRoomDO::getFloorplanId, floorplanId));
    }

    /** 按户型图取房间（设计器一次取全量，这里只在需要单独刷新某层时用） */
    default List<PlanRoomDO> selectListByFloorplanId(Long floorplanId) {
        return selectList(new LambdaQueryWrapperX<PlanRoomDO>()
                .eq(PlanRoomDO::getFloorplanId, floorplanId)
                .orderByAsc(PlanRoomDO::getSort)
                .orderByAsc(PlanRoomDO::getId));
    }
}
