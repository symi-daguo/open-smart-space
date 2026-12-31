/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * HA 实例表上的 frp 列操作（原生 SQL）
 *
 * 刻意**不继承 BaseMapperX<HaInstanceDO>**、也不复用 HaInstanceMapper：
 *   - 实例的 DO/Mapper 由实例模块维护（并行开发中），这边再声明一遍会是两个
 *     BaseMapper 抢同一个表，MP 的 SqlSessionFactory 注册会打架；
 *   - 这里只需要读写 7 个 frp_* 列 + project_id，用不上整对象的字段映射
 *     （尤其 frp_config 是 jsonb，走了 DO 就得配 typeHandler，纯属拖累）。
 *
 * 为什么放在 dal/mysql 而不是 Service 里写 JdbcTemplate：
 *   租户条件由 TenantLineInnerInterceptor 统一补，原生 SQL 也吃得到；
 *   写在一处，别处再想改端口就容易漏掉租户隔离。
 *
 * 注意：这里**不做任何业务校验**（比如端口是否在区间内、实例是否已挂项目），
 * 那是 Service 的事。Mapper 只保证「按 id / server_id 精确改这一行」。
 */
@Mapper
public interface FrpInstanceMapper {

    /** 投影列清单（常量声明必须在用到它的注解之前，避免前向引用踩编译器的坑） */
    String COLUMNS = "id, name, project_id, local_url, base_url, access_url, "
            + "frp_enabled, frp_server_id, frp_remote_port, frp_status, frp_last_seen";

    /**
     * 实例的 frp 相关字段投影
     *
     * 之所以要投影而不是直接用 HaInstanceDO：实例 DO 不归本模块改，
     * 而 frp 需要的 local_url / access_url / project_id 又只有它知道。
     * 列名走 map-underscore-to-camel-case 自动映射，不用 resultMap。
     */
    @Data
    class InstanceFrpView {

        private Long id;
        private String name;
        private Long projectId;
        /** HA 内网地址（老数据可能只有 base_url，Service 里做兜底） */
        private String localUrl;
        private String baseUrl;
        /** 服务端实际访问地址：直连=local_url，走 frp=http://{server_addr}:{remote_port} */
        private String accessUrl;
        private Boolean frpEnabled;
        private Long frpServerId;
        private Integer frpRemotePort;
        /** 0 未配置 1 配置已生成 2 隧道在线 3 隧道断开 4 客户端未启动 */
        private Integer frpStatus;
        private LocalDateTime frpLastSeen;

        /** 内网地址兜底：老实例只有 base_url，迁移 SQL 没跑过时不能当没地址 */
        public String resolveLocalUrl() {
            return localUrl != null && !localUrl.isBlank() ? localUrl : baseUrl;
        }

    }

    @Select("SELECT " + COLUMNS + " FROM iot_ha_instance WHERE id = #{instanceId} AND deleted = 0")
    InstanceFrpView selectFrpView(@Param("instanceId") Long instanceId);

    /**
     * 某服务端上已占用的端口（**跨租户**）
     *
     * excludeInstanceId 是「正在重新分配的那个实例」：换服务端/重分配时要把它自己的
     * 旧端口当成空闲，否则每次都只能拿到下一个更大的端口，端口池会白白漏掉。
     * 没有要排除的实例时传 -1（**不能传 null**：PG 对 `id <> ?` 里的 null 参数
     * 会报 "could not determine data type"）。
     *
     * 为什么必须 @InterceptorIgnore：
     *   remote_port 是 frps 上的**全局**资源，不是租户内资源。不忽略租户条件的话，
     *   租户 B 查占用看不到租户 A 的行，两边都会分到 20000 ——
     *   后起来的 frpc 起不来，或者把 A 顶掉，症状是「偶发某家门店掉线」。
     *   配套的还有 uk_iot_instance_frp_port 唯一索引去掉 tenant_id（见 iot-space-schema.sql），
     *   只改一边都不够：只改查询不改索引 → 撞了是 500 而不是友好提示；
     *   只改索引不改查询 → 照样看不到别家占用。
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT frp_remote_port FROM iot_ha_instance "
            + "WHERE frp_server_id = #{serverId} AND frp_enabled = TRUE AND frp_remote_port IS NOT NULL "
            + "AND deleted = 0 AND id <> #{excludeInstanceId} "
            + "ORDER BY frp_remote_port")
    List<Integer> selectOccupiedPorts(@Param("serverId") Long serverId,
                                      @Param("excludeInstanceId") Long excludeInstanceId);

    /**
     * 同一台**物理** frps 上已占用的端口（跨租户、跨 server 记录）
     *
     * 场景：一套 frps 被多家租户共用，各租户在「frp 服务端」页各建了一条记录
     * （frp_server_id 不同、server_addr 相同）。此时 (frp_server_id, remote_port)
     * 唯一索引拦不住，但 frps 上的端口是全局的 —— 两家会分到同一个端口，
     * 后起来的 frpc 起不来或把前一家顶掉。
     *
     * 所以按 server_addr 再查一遍：租户 B 分配前能看到租户 A 在同址 frps 上占的端口。
     * 同样必须 @InterceptorIgnore，否则只能看到自己租户的行。
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT h.frp_remote_port FROM iot_ha_instance h "
            + "JOIN iot_frp_server s ON s.id = h.frp_server_id AND s.deleted = 0 "
            + "WHERE s.server_addr = #{serverAddr} AND h.frp_enabled = TRUE "
            + "AND h.frp_remote_port IS NOT NULL AND h.deleted = 0 AND h.id <> #{excludeInstanceId} "
            + "ORDER BY h.frp_remote_port")
    List<Integer> selectOccupiedPortsByServerAddr(@Param("serverAddr") String serverAddr,
                                                  @Param("excludeInstanceId") Long excludeInstanceId);

    /** 某服务端上还在生效的隧道（删除服务端前的守卫；只算 enabled 的，停用的实例不挡删除） */
    @Select("SELECT " + COLUMNS + " FROM iot_ha_instance "
            + "WHERE frp_server_id = #{serverId} AND frp_enabled = TRUE AND deleted = 0 "
            + "ORDER BY id")
    List<InstanceFrpView> selectEnabledByServerId(@Param("serverId") Long serverId);

    /** 所有走 frp 的实例，组网总览用 */
    @Select("SELECT " + COLUMNS + " FROM iot_ha_instance "
            + "WHERE frp_enabled = TRUE AND frp_remote_port IS NOT NULL AND deleted = 0 "
            + "ORDER BY id")
    List<InstanceFrpView> selectAllEnabled();

    /**
     * 绑定端口并回填访问地址
     *
     * access_url 由 Service 拼好传进来（http://{server_addr}:{remote_port}）：
     * 拼串逻辑只留一份，否则「启用」和「刷新状态」两处各拼一次，改规则时必漏。
     */
    @Update("UPDATE iot_ha_instance SET frp_enabled = TRUE, frp_server_id = #{serverId}, "
            + "frp_remote_port = #{remotePort}, frp_status = 1, access_url = #{accessUrl}, "
            + "frp_last_seen = NULL, update_time = NOW() "
            + "WHERE id = #{instanceId} AND deleted = 0")
    int bindFrp(@Param("instanceId") Long instanceId,
                @Param("serverId") Long serverId,
                @Param("remotePort") Integer remotePort,
                @Param("accessUrl") String accessUrl);

    /**
     * 释放端口并退回直连地址
     *
     * frp_server_id 故意保留：它是「这台 HA 上次挂在哪台 frps 上」的线索，
     * 排查说「明明配过」的时候有用；端口置 NULL 后它不影响端口池，
     * 删除服务端的守卫也只统计 frp_enabled = TRUE 的行，不会误挡。
     */
    @Update("UPDATE iot_ha_instance SET frp_enabled = FALSE, frp_remote_port = NULL, frp_status = 0, "
            + "access_url = COALESCE(local_url, base_url), frp_last_seen = NULL, update_time = NOW() "
            + "WHERE id = #{instanceId} AND deleted = 0")
    int releaseFrp(@Param("instanceId") Long instanceId);

    /** 探活成功：状态 + 最近在线时间一起写 */
    @Update("UPDATE iot_ha_instance SET frp_status = #{status}, frp_last_seen = #{lastSeen}, "
            + "update_time = NOW() WHERE id = #{instanceId} AND deleted = 0")
    int markOnline(@Param("instanceId") Long instanceId,
                   @Param("status") Integer status,
                   @Param("lastSeen") LocalDateTime lastSeen);

    /**
     * 探活失败：只改状态，**不动 frp_last_seen**
     *
     * last_seen 的语义是「最近一次成功」，失败也覆盖的话页面上就分不清
     * 是刚挂的还是挂了一周（和实例表的 last_heartbeat 一个道理）。
     */
    @Update("UPDATE iot_ha_instance SET frp_status = #{status}, update_time = NOW() "
            + "WHERE id = #{instanceId} AND deleted = 0")
    int markOffline(@Param("instanceId") Long instanceId, @Param("status") Integer status);

}
