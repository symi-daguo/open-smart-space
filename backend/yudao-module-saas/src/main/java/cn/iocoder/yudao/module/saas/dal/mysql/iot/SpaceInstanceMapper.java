/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 空间 ↔ HA 实例归属 Mapper（只碰归属两列 + 只读统计）
 *
 * 为什么要单独一个 Mapper，而不是复用 HaInstanceMapper：
 *   HaInstanceDO 是实例模块的实体，没有 projectId / spaceId 字段，
 *   而且那个文件还在被并行修改。归属这件事只要两条 SQL —— 一条改两列、几条统计 ——
 *   独立出来零冲突，也不会把别人的实体字段带着一起演进。
 *
 * 所有 SQL 都是原生 SQL，租户条件由 TenantLineInnerInterceptor 自动补
 * （和 HaInstanceMapper#selectDeviceCountByInstanceId 的做法一致）。
 *
 * 为什么没有一条 JOIN 查询「空间 → 实例 → 设备」：
 *   PG 上 JOIN + 拦截器补 tenant_id 容易出「两张表都补、别名对不上」的怪 SQL，
 *   这里拆成「按空间查实例」+「按实例分组数设备」两条单表 SQL，在 Java 里聚合，
 *   可读性和出错概率都更好。
 */
@Mapper
public interface SpaceInstanceMapper {

    /**
     * 把实例挂到项目 / 空间
     *
     * spaceId 允许为 null —— 这就是「项目级」挂法：整店一个 HA，管全场。
     * 用原生 UPDATE 而不是 updateById，是因为 HaInstanceDO 根本没有这两列，
     * 而且这里只需要改这两列，不想顺带把别的字段（尤其是 access_token）带进 SET。
     */
    @Update("UPDATE iot_ha_instance SET project_id = #{projectId}, space_id = #{spaceId}, "
            + "update_time = CURRENT_TIMESTAMP WHERE id = #{instanceId} AND deleted = 0")
    int updateInstanceBinding(@Param("instanceId") Long instanceId,
                              @Param("projectId") Long projectId,
                              @Param("spaceId") Long spaceId);

    /** 绑定前确认实例存在（不查 HaInstanceDO，避免和实例模块耦合） */
    @Select("SELECT COUNT(1) FROM iot_ha_instance WHERE id = #{instanceId} AND deleted = 0")
    Long selectInstanceCountById(@Param("instanceId") Long instanceId);

    /** 删除空间的守卫：这个空间自己挂了几台 */
    @Select("SELECT COUNT(1) FROM iot_ha_instance WHERE space_id = #{spaceId} AND deleted = 0")
    Long selectInstanceCountBySpaceId(@Param("spaceId") Long spaceId);

    /** 项目下的实例总数 */
    @Select("SELECT COUNT(1) FROM iot_ha_instance WHERE project_id = #{projectId} AND deleted = 0")
    Long selectInstanceCountByProjectId(@Param("projectId") Long projectId);

    /** 项目下的在线实例数（status = 1 在线） */
    @Select("SELECT COUNT(1) FROM iot_ha_instance WHERE project_id = #{projectId} "
            + "AND status = 1 AND deleted = 0")
    Long selectOnlineInstanceCountByProjectId(@Param("projectId") Long projectId);

    /**
     * 某个空间（含子孙）下挂的实例
     *
     * 列名用 PG 的带引号别名，否则 PG 会把 spaceId 折成小写 spaceid，
     * Java 侧 row.get("spaceId") 永远拿到 null。
     */
    @Select("<script>"
            + "SELECT id, name, space_id AS \"spaceId\", base_url AS \"baseUrl\", "
            + "       status, version, location, last_error AS \"lastError\" "
            + "FROM iot_ha_instance WHERE deleted = 0 AND space_id IN "
            + "<foreach collection='spaceIds' item='sid' open='(' separator=',' close=')'>#{sid}</foreach>"
            + " ORDER BY space_id, id"
            + "</script>")
    List<Map<String, Object>> selectInstanceListBySpaceIds(@Param("spaceIds") Collection<Long> spaceIds);

    /** 整个项目下挂了实例的（含项目级 space_id 为 null） */
    @Select("SELECT id, name, space_id AS \"spaceId\", base_url AS \"baseUrl\", "
            + "       status, version, location, last_error AS \"lastError\" "
            + "FROM iot_ha_instance WHERE project_id = #{projectId} AND deleted = 0 "
            + "ORDER BY space_id NULLS FIRST, id")
    List<Map<String, Object>> selectInstanceListByProjectId(@Param("projectId") Long projectId);

    /**
     * 项目下每个空间挂了几台实例
     *
     * 一条 GROUP BY 拿全量，不要在 Java 里 for 每个节点查一次（树有几十个节点就是几十次往返）。
     * space_id 为 null 的行是项目级实例，调用方按「项目级」单独展示。
     */
    @Select("SELECT space_id AS \"spaceId\", COUNT(1) AS \"instanceCount\" FROM iot_ha_instance "
            + "WHERE project_id = #{projectId} AND deleted = 0 GROUP BY space_id")
    List<Map<String, Object>> selectInstanceCountGroupBySpace(@Param("projectId") Long projectId);

    /** 这批实例各自挂了多少台设备 */
    @Select("<script>"
            + "SELECT instance_id AS \"instanceId\", COUNT(1) AS \"deviceCount\" FROM iot_device "
            + "WHERE deleted = 0 AND instance_id IN "
            + "<foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + " GROUP BY instance_id"
            + "</script>")
    List<Map<String, Object>> selectDeviceCountGroupByInstance(@Param("instanceIds") Collection<Long> instanceIds);

    /** 这批实例各自有多少台可用设备（iot_device.available = true） */
    @Select("<script>"
            + "SELECT instance_id AS \"instanceId\", COUNT(1) AS \"deviceCount\" FROM iot_device "
            + "WHERE deleted = 0 AND available = true AND instance_id IN "
            + "<foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + " GROUP BY instance_id"
            + "</script>")
    List<Map<String, Object>> selectOnlineDeviceCountGroupByInstance(
            @Param("instanceIds") Collection<Long> instanceIds);

}
