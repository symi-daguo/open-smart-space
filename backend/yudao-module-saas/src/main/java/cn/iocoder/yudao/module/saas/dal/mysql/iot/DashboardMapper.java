/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardCommonVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardTrendRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 数据看板聚合查询 Mapper
 *
 * 三件必须知道的事：
 *
 * 1. 这里刻意不 extends BaseMapperX&lt;XxxDO&gt;
 *    看板一个实体都不查，全是 COUNT / SUM / GROUP BY。绑一个 DO 进来只会让人以为
 *    这里能 selectById。所以就是一个纯 @Select 的 @Mapper 接口，
 *    扫描靠 YudaoMybatisAutoConfiguration 的 @MapperScan(annotationClass = Mapper.class)。
 *
 * 2. 不写 tenant_id 条件
 *    TenantLineInnerInterceptor 会给**所有** SQL（含原生 @Select、含 LEFT JOIN 的 ON）
 *    自动补 tenant_id，手写反而会变成 `tenant_id = 1 AND tenant_id = 1`。
 *    同理 deleted = 0 也不会自动加 —— 原生 SQL 绕过了 @TableLogic，必须自己写。
 *
 * 3. 「设备归属哪个项目」统一口径：COALESCE(iot_device.project_id, iot_ha_instance.project_id)
 *    设备自己挂了项目就用它（人工绑定的最准），没挂就跟着所在的 HA 走。
 *    「实例归属哪个项目」同理：COALESCE(iot_space.project_id, iot_ha_instance.project_id)，
 *    实例挂在某个房间下时以房间所属项目为准。
 *    口径写在一个地方（每段 SQL 里重复但一致），所以 KPI 的总数一定等于列表各行之和。
 *
 * 所有 SQL 都用 SUM(CASE WHEN ... THEN 1 ELSE 0 END) 而不是 COUNT(*) FILTER (WHERE ...)：
 * FILTER 是 PG 方言，JSqlParser（租户拦截器要靠它改写 SQL）对它的支持不如 CASE 稳，
 * 这里不冒这个险。
 */
@Mapper
public interface DashboardMapper {

    // ==================== 一、全局总览 ====================

    /**
     * 项目数
     *
     * 这里刻意用「一条 SQL 一个数」而不是 `SELECT (SELECT COUNT(*) ...) AS p, (SELECT ...) AS s`：
     * 标量子查询虽然能一条搞定，但租户拦截器要靠 JSqlParser 改写嵌套子查询，
     * 一旦解析不了就是启动/调用时报错。这两条都在几毫秒量级，不值得为省一次往返冒这个险。
     */
    @Select("SELECT COUNT(*) FROM prj_project WHERE deleted = 0")
    Long selectProjectCount();

    /**
     * 空间数（全租户，不分项目）
     */
    @Select("SELECT COUNT(*) FROM iot_space WHERE deleted = 0")
    Long selectSpaceCount();

    /**
     * 实例总数 + 在线实例数（status = 1）
     *
     * @param instanceIds 授权范围内的实例；null 表示不限制。
     *                    空集合不要传进来（IN () 非法），调用方先判空返回全 0。
     */
    @Select("<script>"
            + "SELECT COUNT(*) AS instance_count, "
            + "       COALESCE(SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END), 0) AS instance_online "
            + "  FROM iot_ha_instance WHERE deleted = 0 "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + "</script>")
    DashboardCommonVO.Kpi selectOverviewInstanceKpi(@Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 设备总数 + 在线设备数 + 未关联产品的设备数
     *
     * @param instanceIds 授权范围内的实例；null 不限制，空集合由调用方提前返回全 0
     */
    @Select("<script>"
            + "SELECT COUNT(*) AS device_count, "
            + "       COALESCE(SUM(CASE WHEN available THEN 1 ELSE 0 END), 0) AS device_online, "
            + "       COALESCE(SUM(CASE WHEN product_id IS NULL THEN 1 ELSE 0 END), 0) AS unbound_device_count "
            + "  FROM iot_device WHERE deleted = 0 "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + "</script>")
    DashboardCommonVO.Kpi selectOverviewDeviceKpi(@Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 项目清单（只取 id + name，用来给下面三条分组统计当骨架）
     */
    @Select("SELECT id AS project_id, name AS project_name FROM prj_project WHERE deleted = 0")
    List<DashboardCommonVO.ProjectStat> selectProjectList();

    /**
     * 按项目分组的实例数
     *
     * 为什么不把项目、实例、设备三张表 JOIN 成一条 SQL：
     * 一个项目有多实例、每实例有多设备，JOIN 出来是笛卡尔积，
     * COUNT(*) 会翻倍。要么 COUNT(DISTINCT ...)（贵且容易写错），
     * 要么分三条分组查询在 Service 里按 projectId 合并 —— 每条最多返回「项目数」行（8 行），
     * 合并成本可以忽略。看板所有「按项目」的统计都走这个套路。
     */
    @Select("<script>"
            + "SELECT COALESCE(sp.project_id, i.project_id) AS project_id, "
            + "       COUNT(*) AS instance_count, "
            + "       COALESCE(SUM(CASE WHEN i.status = 1 THEN 1 ELSE 0 END), 0) AS instance_online "
            + "  FROM iot_ha_instance i "
            + "  LEFT JOIN iot_space sp ON sp.id = i.space_id AND sp.deleted = 0 "
            + " WHERE i.deleted = 0 AND COALESCE(sp.project_id, i.project_id) IS NOT NULL "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND i.id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " GROUP BY COALESCE(sp.project_id, i.project_id)"
            + "</script>")
    List<DashboardCommonVO.ProjectStat> selectProjectInstanceStatList(
            @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 按项目分组的设备数
     */
    @Select("<script>"
            + "SELECT COALESCE(d.project_id, i.project_id) AS project_id, "
            + "       COUNT(*) AS device_count, "
            + "       COALESCE(SUM(CASE WHEN d.available THEN 1 ELSE 0 END), 0) AS device_online "
            + "  FROM iot_device d "
            + "  LEFT JOIN iot_ha_instance i ON i.id = d.instance_id AND i.deleted = 0 "
            + " WHERE d.deleted = 0 AND COALESCE(d.project_id, i.project_id) IS NOT NULL "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND d.instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " GROUP BY COALESCE(d.project_id, i.project_id)"
            + "</script>")
    List<DashboardCommonVO.ProjectStat> selectProjectDeviceStatList(
            @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 按项目分组的空间数
     *
     * 注意方法名不能和下面的 selectSpaceStatList 撞：MyBatis 的 statement id 是
     * 「接口名.方法名」，同名重载会在启动时抛 StrictMap 的 already contains value。
     */
    @Select("SELECT project_id, COUNT(*) AS space_count FROM iot_space WHERE deleted = 0 GROUP BY project_id")
    List<DashboardCommonVO.ProjectStat> selectProjectSpaceCountGroupByProject();

    /**
     * 按域分组的设备数（全局）
     */
    @Select("<script>"
            + "SELECT domain, COUNT(*) AS \"count\", "
            + "       COALESCE(SUM(CASE WHEN available THEN 1 ELSE 0 END), 0) AS online_count "
            + "  FROM iot_device "
            + " WHERE deleted = 0 AND domain IS NOT NULL AND domain &lt;&gt; '' "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " GROUP BY domain ORDER BY COUNT(*) DESC"
            + "</script>")
    List<DashboardCommonVO.DomainStat> selectOverviewDomainStatList(
            @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 异常实例提醒：status != 1（未连接 / 离线 / 异常）最多 10 条
     *
     * 未连接（0）也算进来：一个从没探活过的实例，在老板眼里就是「不知道通不通」，
     * 混在正常里反而是隐患。
     */
    @Select("<script>"
            + "SELECT id AS instance_id, name, status, last_error, last_heartbeat "
            + "  FROM iot_ha_instance "
            + " WHERE deleted = 0 AND status &lt;&gt; 1 "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " ORDER BY status DESC, id ASC LIMIT 10"
            + "</script>")
    List<DashboardCommonVO.InstanceWarning> selectInstanceWarningList(
            @Param("instanceIds") Collection<Long> instanceIds);

    // ==================== 二、单项目看板 ====================

    /**
     * 项目下的空间数
     */
    @Select("SELECT COUNT(*) FROM iot_space WHERE deleted = 0 AND project_id = #{projectId}")
    Long selectProjectSpaceCount(@Param("projectId") Long projectId);

    /**
     * 项目下「没挂任何 HA 实例」的空间数
     *
     * 用 LEFT JOIN + i.id IS NULL 而不是 NOT EXISTS：语义一样，
     * 但租户拦截器改写 JOIN 的条件比改写子查询更稳（子查询解析失败会直接报错，
     * 而漏加租户条件的子查询会把别家数据算进来，这种错更难发现）。
     *
     * 口径是「没有实例**直接**挂在这个空间上」，不看上级覆盖：
     * 一个楼栋挂了 HA，理论上楼栋下的房间都被覆盖了，但那是推断不是事实，
     * 看板只报事实 —— 需要的话让用户在房间里也挂一次实例。
     */
    @Select("SELECT COUNT(*) FROM iot_space s " +
            "  LEFT JOIN iot_ha_instance i ON i.space_id = s.id AND i.deleted = 0 " +
            " WHERE s.deleted = 0 AND s.project_id = #{projectId} AND i.id IS NULL")
    Long selectProjectSpaceWithoutInstance(@Param("projectId") Long projectId);

    /**
     * 项目下的实例数 + 在线实例数
     *
     * @param instanceIds 授权范围内的实例；null 不限制，空集由 Service 提前返回空看板
     */
    @Select("<script>"
            + "SELECT COUNT(*) AS instance_count, "
            + "       COALESCE(SUM(CASE WHEN i.status = 1 THEN 1 ELSE 0 END), 0) AS instance_online "
            + "  FROM iot_ha_instance i "
            + "  LEFT JOIN iot_space sp ON sp.id = i.space_id AND sp.deleted = 0 "
            + " WHERE i.deleted = 0 AND COALESCE(sp.project_id, i.project_id) = #{projectId} "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND i.id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + "</script>")
    DashboardCommonVO.Kpi selectProjectInstanceKpi(@Param("projectId") Long projectId,
                                                  @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 项目下的设备数 + 在线设备数 + 未关联产品数
     *
     * @param instanceIds 授权范围内的实例；null 不限制，空集由 Service 提前返回空看板
     */
    @Select("<script>"
            + "SELECT COUNT(*) AS device_count, "
            + "       COALESCE(SUM(CASE WHEN d.available THEN 1 ELSE 0 END), 0) AS device_online, "
            + "       COALESCE(SUM(CASE WHEN d.product_id IS NULL THEN 1 ELSE 0 END), 0) AS unbound_device_count "
            + "  FROM iot_device d "
            + "  LEFT JOIN iot_ha_instance i ON i.id = d.instance_id AND i.deleted = 0 "
            + " WHERE d.deleted = 0 AND COALESCE(d.project_id, i.project_id) = #{projectId} "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND d.instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + "</script>")
    DashboardCommonVO.Kpi selectProjectDeviceKpi(@Param("projectId") Long projectId,
                                                @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 空间维度统计（含下级空间的设备汇总）
     *
     * 两段逻辑值得解释：
     *   ① instance_count 只算「直接挂在这个空间上」的实例 —— 这是事实，不能往上汇总，
     *      否则一个城市节点会显示挂了几十台 HA，误导用户以为城市节点是个部署单元。
     *   ② device_count / device_online 要**含下级**：楼栋行如果只显示自己身上挂的设备
     *      （通常是 0），整棵树看起来像没数据。汇总靠 path 前缀匹配自己做，
     *      不用递归 CTE：path 是物化路径 '/1/5/12/'，祖先路径一定是后代路径的前缀，
     *      `c.path LIKE p.path || '%'` 一步到位，而且走了 idx_iot_space_path。
     *
     * 已知口径缺口（文档里也写了）：设备是通过「实例→空间」落到树上的，
     * 挂在项目级（space_id 为空）的 HA 上的设备不会出现在任何空间行里，
     * 只计入项目总量。这种差值在页面上用「未挂到空间的设备」提示，不硬凑。
     *
     * 授权：两个子查询里的实例/设备都按 instanceIds 过滤，否则只被授权实例 A 的账号
     * 能看到同项目下别人实例的设备量。空间行本身不过滤（空间属于项目、不挂实例），
     * 看不见的实例在这些行里就是 0。
     */
    @Select("<script>"
            + "SELECT s.id AS space_id, s.name AS space_name, s.space_type, s.level, "
            + "       COALESCE(inst.instance_count, 0) AS instance_count, "
            + "       COALESCE(dev.device_count, 0) AS device_count, "
            + "       COALESCE(dev.device_online, 0) AS device_online "
            + "  FROM iot_space s "
            + "  LEFT JOIN (SELECT i.space_id AS space_id, COUNT(*) AS instance_count "
            + "               FROM iot_ha_instance i "
            + "              WHERE i.deleted = 0 AND i.space_id IS NOT NULL "
            + "              <if test='instanceIds != null and instanceIds.size() > 0'>"
            + "                AND i.id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "              </if>"
            + "              GROUP BY i.space_id) inst ON inst.space_id = s.id "
            + "  LEFT JOIN (SELECT p.id AS space_id, "
            + "                    COUNT(d.id) AS device_count, "
            + "                    COALESCE(SUM(CASE WHEN d.available THEN 1 ELSE 0 END), 0) AS device_online "
            + "               FROM iot_space p "
            + "               JOIN iot_space c ON c.deleted = 0 AND c.path LIKE p.path || '%' "
            + "               JOIN iot_ha_instance i ON i.space_id = c.id AND i.deleted = 0 "
            + "               JOIN iot_device d ON d.instance_id = i.id AND d.deleted = 0 "
            + "              WHERE p.deleted = 0 "
            + "              <if test='instanceIds != null and instanceIds.size() > 0'>"
            + "                AND i.id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "              </if>"
            + "              GROUP BY p.id) dev ON dev.space_id = s.id "
            + " WHERE s.deleted = 0 AND s.project_id = #{projectId} "
            + " ORDER BY s.path ASC, s.sort ASC, s.id ASC"
            + "</script>")
    List<DashboardCommonVO.SpaceStat> selectSpaceStatList(@Param("projectId") Long projectId,
                                                          @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 项目下按域分组的设备数（带在线数）
     */
    @Select("<script>"
            + "SELECT d.domain, COUNT(*) AS \"count\", "
            + "       COALESCE(SUM(CASE WHEN d.available THEN 1 ELSE 0 END), 0) AS online_count "
            + "  FROM iot_device d "
            + "  LEFT JOIN iot_ha_instance i ON i.id = d.instance_id AND i.deleted = 0 "
            + " WHERE d.deleted = 0 AND d.domain IS NOT NULL AND d.domain != '' "
            + "   AND COALESCE(d.project_id, i.project_id) = #{projectId} "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND d.instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " GROUP BY d.domain ORDER BY COUNT(*) DESC"
            + "</script>")
    List<DashboardCommonVO.DomainStat> selectProjectDomainStatList(@Param("projectId") Long projectId,
                                                                  @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 项目下的离线设备（available = false），最多 20 条
     */
    @Select("<script>"
            + "SELECT d.id AS device_id, d.entity_id, d.friendly_name, d.domain, "
            + "       i.name AS instance_name, d.state, d.last_synced "
            + "  FROM iot_device d "
            + "  LEFT JOIN iot_ha_instance i ON i.id = d.instance_id AND i.deleted = 0 "
            + " WHERE d.deleted = 0 AND d.available = FALSE "
            + "   AND COALESCE(d.project_id, i.project_id) = #{projectId} "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND d.instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " ORDER BY d.last_synced ASC, d.id ASC LIMIT 20"
            + "</script>")
    List<DashboardCommonVO.DeviceWarning> selectProjectDeviceWarningList(
            @Param("projectId") Long projectId, @Param("instanceIds") Collection<Long> instanceIds);

    // ==================== 三、趋势 ====================

    /**
     * 窗口开始前就存在的设备数（趋势图的累计基数）
     */
    @Select("<script>"
            + "SELECT COUNT(*) FROM iot_device WHERE deleted = 0 AND create_time &lt; #{before} "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + "</script>")
    Long selectDeviceCountBefore(@Param("before") LocalDateTime before,
                                 @Param("instanceIds") Collection<Long> instanceIds);

    /**
     * 每日新增设备数（按 create_time 的日期分组）
     *
     * 注意 create_time 是「本地首次同步进库的时间」，不是设备出厂/安装时间。
     * HA 那边没有安装时间这个字段，所以设备装机时间的真实值拿不到 ——
     * 看板上写的是「入库新增」而不是「新装设备」，不偷换概念。
     */
    @Select("<script>"
            + "SELECT CAST(create_time AS date) AS stat_date, COUNT(*) AS new_count "
            + "  FROM iot_device "
            + " WHERE deleted = 0 AND create_time &gt;= #{start} "
            + "<if test='instanceIds != null and instanceIds.size() > 0'>"
            + "   AND instance_id IN <foreach collection='instanceIds' item='iid' open='(' separator=',' close=')'>#{iid}</foreach>"
            + "</if>"
            + " GROUP BY CAST(create_time AS date) "
            + " ORDER BY stat_date ASC"
            + "</script>")
    List<DashboardTrendRespVO.DailyNewDevice> selectDailyNewDeviceList(@Param("start") LocalDateTime start,
                                                                      @Param("instanceIds") Collection<Long> instanceIds);

}
