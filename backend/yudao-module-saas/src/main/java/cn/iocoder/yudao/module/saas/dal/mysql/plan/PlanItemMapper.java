package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanItemMapper extends BaseMapperX<PlanItemDO> {

    default List<PlanItemDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanItemDO>()
                .eq(PlanItemDO::getPlanId, planId)
                .orderByAsc(PlanItemDO::getSort)
                .orderByAsc(PlanItemDO::getId));
    }

    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanItemDO>().eq(PlanItemDO::getPlanId, planId));
    }

    /** 房间里的点位数 —— 删房间前要数，有设备就不让删（删了明细还在，只是从图上消失） */
    default Long selectCountByRoomId(Long roomId) {
        return selectCount(new LambdaQueryWrapperX<PlanItemDO>()
                .eq(PlanItemDO::getRoomId, roomId));
    }
}
