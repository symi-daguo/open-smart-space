/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DevicePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface DeviceMapper extends BaseMapperX<DeviceDO> {

    default PageResult<DeviceDO> selectPage(DevicePageReqVO reqVO) {
        LambdaQueryWrapperX<DeviceDO> wrapper = new LambdaQueryWrapperX<DeviceDO>()
                // 实例级授权：只查当前账号能看见的实例。集合为 null 表示不限制（超管/未配授权）
                .inIfPresent(DeviceDO::getInstanceId, reqVO.getVisibleInstanceIds())
                .eqIfPresent(DeviceDO::getInstanceId, reqVO.getInstanceId())
                .eqIfPresent(DeviceDO::getDomain, reqVO.getDomain())
                .likeIfPresent(DeviceDO::getAreaName, reqVO.getAreaName())
                .eqIfPresent(DeviceDO::getAvailable, reqVO.getAvailable())
                .eqIfPresent(DeviceDO::getProjectId, reqVO.getProjectId());
        /*
         * 房间过滤同时匹配 room_name 与 area_name
         *
         * room_name 是系统里手工指定的房间；area_name 是从 HA 同步下来的区域。
         * 现场两种都会用：有的客户在 HA 里分好了 area 但没在本系统指定房间，
         * 有的反过来。只匹配 room_name 的话，前一类客户在设计器里点「本房间」
         * 永远是空列表 —— 而他们其实是配过的，只是配在 HA 那边。
         */
        if (StringUtils.hasText(reqVO.getRoomName())) {
            String room = reqVO.getRoomName().trim();
            wrapper.and(q -> q.like(DeviceDO::getRoomName, room).or().like(DeviceDO::getAreaName, room));
        }
        // 是否已关联产品：三态（null 不过滤 / true 已关联 / false 未关联）
        // 这里必须显式判 Boolean.TRUE/FALSE，不能靠 eqIfPresent —— 产品经理要的「未关联」正好是 product_id IS NULL
        if (Boolean.TRUE.equals(reqVO.getHasProduct())) {
            wrapper.isNotNull(DeviceDO::getProductId);
        } else if (Boolean.FALSE.equals(reqVO.getHasProduct())) {
            wrapper.isNull(DeviceDO::getProductId);
        }
        // 关键字同时打 friendlyName 与 entityId：装机现场通常是抄 HA 里的实体名来搜
        if (StringUtils.hasText(reqVO.getKeyword())) {
            String kw = reqVO.getKeyword().trim();
            wrapper.and(q -> q.like(DeviceDO::getFriendlyName, kw).or().like(DeviceDO::getEntityId, kw));
        }
        wrapper.orderByDesc(DeviceDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 查某个实例下已有的全部设备（同步用）
     *
     * 同步的核心就是「一次把本实例的实体全捞出来放内存里比对」，
     * 而不是拿到 HA 的 200 条实体后逐条去库 SELECT 一遍（200 次往返）。
     */
    default List<DeviceDO> selectListByInstanceId(Long instanceId) {
        return selectList(new LambdaQueryWrapperX<DeviceDO>()
                .eq(DeviceDO::getInstanceId, instanceId));
    }

    /**
     * 删除某实例下的全部设备
     *
     * 为什么需要：设备是 HA 的镜像数据，没有独立的业务生命周期 ——
     * 实例被移除后这些行没有任何页面能读到。
     * 而 DeviceController 没有开放单删接口（镜像删了下一次同步又会回来），
     * 于是「实例同步过设备」就变成了「实例永远删不掉」：
     * deleteInstance 会因设备数 > 0 拒绝，用户又没有别的路可走。
     * 这个方法供 deleteInstance 在移除实例时一并清掉镜像设备。
     */
    default int deleteByInstanceId(Long instanceId) {
        return delete(new LambdaQueryWrapperX<DeviceDO>()
                .eq(DeviceDO::getInstanceId, instanceId));
    }

    /**
     * 按 (实例, 实体) 查单条
     *
     * 刻意不用 selectOne(wrapper)：MP 3.5.17 的 selectOne 走游标，
     * 在 PG 上会踩到 statement already closed，统一用 selectList + LIMIT 1。
     */
    default DeviceDO selectByInstanceIdAndEntityId(Long instanceId, String entityId) {
        List<DeviceDO> list = selectList(new LambdaQueryWrapperX<DeviceDO>()
                .eq(DeviceDO::getInstanceId, instanceId)
                .eq(DeviceDO::getEntityId, entityId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按实体 ID 跨实例查单条（原生场景实体存在性校验用） */
    default DeviceDO selectByEntityId(String entityId) {
        List<DeviceDO> list = selectList(new LambdaQueryWrapperX<DeviceDO>()
                .eq(DeviceDO::getEntityId, entityId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default Long selectCountByProductIdPresent(boolean present) {
        LambdaQueryWrapper<DeviceDO> wrapper = new LambdaQueryWrapperX<DeviceDO>();
        if (present) {
            wrapper.isNotNull(DeviceDO::getProductId);
        } else {
            wrapper.isNull(DeviceDO::getProductId);
        }
        return selectCount(wrapper);
    }

    /**
     * 按 domain 分组计数
     *
     * 用 group by 让数据库算，不要把全表捞回来在 Java 里 for 循环累加 ——
     * 一个门店几千个传感器时这个差别很明显。
     *
     * @param instanceIds 授权范围内的实例；**null 表示不限制**。
     *                    空集合不要传进来（IN () 是非法 SQL），调用方先判空返回全 0。
     */
    default List<Map<String, Object>> selectDomainCountList(Collection<Long> instanceIds) {
        QueryWrapper<DeviceDO> wrapper = new QueryWrapper<>();
        wrapper.select("domain", "COUNT(1) AS cnt");
        if (instanceIds != null && !instanceIds.isEmpty()) {
            wrapper.in("instance_id", instanceIds);
        }
        wrapper.groupBy("domain");
        return selectMaps(wrapper);
    }

    /**
     * 已关联 / 未关联产品的设备数
     *
     * @param instanceIds 同 selectDomainCountList：null 不限制，空集合由调用方提前返回 0
     */
    default Long selectCountByProductIdPresent(boolean present, Collection<Long> instanceIds) {
        LambdaQueryWrapperX<DeviceDO> wrapper = new LambdaQueryWrapperX<>();
        if (present) {
            wrapper.isNotNull(DeviceDO::getProductId);
        } else {
            wrapper.isNull(DeviceDO::getProductId);
        }
        // inIfPresent 对 null 跳过、对空集也跳过（调用方已保证不会是空集）
        wrapper.inIfPresent(DeviceDO::getInstanceId, instanceIds);
        return selectCount(wrapper);
    }

    /**
     * 批量挂到某项目某房间：一条 UPDATE，不做逐条更新
     *
     * roomName 允许为空（只挂项目不指定房间），所以这里用 SQL 直接 set，
     * 而不是靠实体非空字段拼 SET。
     */
    default int updateBind(Collection<Long> ids, Long projectId, String roomName) {
        DeviceDO updateObj = new DeviceDO();
        updateObj.setProjectId(projectId);
        updateObj.setRoomName(roomName);
        return update(updateObj, new LambdaQueryWrapperX<DeviceDO>()
                .in(DeviceDO::getId, ids));
    }
}
