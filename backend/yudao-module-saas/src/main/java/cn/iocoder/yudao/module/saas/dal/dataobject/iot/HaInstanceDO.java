/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import io.swagger.v3.oas.annotations.media.Schema;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * Home Assistant 实例 DO
 *
 * 一个租户可以接多个 HA（总部一套、门店各一套），设备表 iot_device 通过 instance_id 指回来。
 *
 * 两个 PG 强类型点：
 *   1. frp_config 是 jsonb —— 必须 autoResultMap = true + JsonbTypeHandler，
 *      否则写入报 "column frp_config is of type jsonb but expression is of type character varying"；
 *   2. status 是 smallint —— 用 Integer，别用枚举，MP 不认。
 *
 * access_token 存明文（HA 的长期令牌没法做哈希，用它去调 HA 必须是原文），
 * 但对外接口一律只回掩码，见 HaInstanceServiceImpl#toRespVO。
 */
@TableName(value = "iot_ha_instance", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class HaInstanceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 实例名，同租户内唯一，如「总部 HA」 */
    private String name;

    /** HA 根地址，不带结尾斜杠，如 http://192.0.2.10:8123 */
    private String baseUrl;

    /** 长期访问令牌（HA「个人资料 → 安全 → 长期访问令牌」里创建） */
    private String accessToken;

    /** 部署位置，如「演示机房」 */
    private String location;

    /** HA 版本，连接测试成功时从 /api/config 自动回填 */
    private String version;

    /** 0 未连接 1 在线 2 离线 3 异常 */
    private Integer status;

    /** 最近一次心跳/连接测试成功的时间 */
    private LocalDateTime lastHeartbeat;

    /** 最近一次失败原因，成功后清空 */
    private String lastError;

    /** frp 反向代理配置（JSON 字符串），由「生成 frp 配置」写入 */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String frpConfig;

    private String remark;


    // ==================== 归属与组网（0.0.3 增量） ====================
    //
    // 这几个字段由「空间」模块和「frp」模块写入（它们各自用原生 SQL 更新，
    // 不改这个 DO —— 并行开发时的边界约定）。但**查询必须走这个 DO**，
    // 否则 BeanUtils 把 DO 转 VO 时这些字段全是 null，
    // 前端拿到的 access_url / frp 状态就永远是空的（踩过一次）。

    @Schema(description = "所属项目编号")
    private Long projectId;

    @Schema(description = "所属空间编号，为空表示挂在项目级")
    private Long spaceId;

    @Schema(description = "HA 内网地址，frp 客户端用")
    private String localUrl;

    @Schema(description = "服务端实际访问地址：直连=localUrl，走 frp=http://{server}:{port}")
    private String accessUrl;

    @Schema(description = "是否启用 frp")
    private Boolean frpEnabled;

    @Schema(description = "frp 服务端编号")
    private Long frpServerId;

    @Schema(description = "frps 上占用的端口")
    private Integer frpRemotePort;

    @Schema(description = "隧道状态：0 未配置 1 配置已生成 2 在线 3 断开 4 客户端未启动")
    private Integer frpStatus;

    @Schema(description = "隧道最后一次连通时间")
    private LocalDateTime frpLastSeen;

    /**
     * 服务端实际访问地址 —— 服务端发起的任何 HA 请求都必须用它
     *
     * 直连时 = baseUrl；启用 frp 时 = accessUrl（frps 上的隧道地址，只有它服务端可达）。
     * 这个区分是血泪教训：生产环境 baseUrl 是门店内网 192.168.x.x，
     * 服务端从机房/云上根本拨不过去，直连场景两个地址相同所以看不出问题。
     *
     * 调用口径（改 iot 代码前先看这条）：
     *   - 同步设备 / 刷新设备状态 / 单设备控制 / 场景下发 / 连接探活 → effectiveUrl()
     *   - 生成 frpc 客户端配置（给客户内网那台机器用）→ baseUrl 或 localUrl，**不能**用这个
     */
    public String effectiveUrl() {
        return Boolean.TRUE.equals(frpEnabled) && accessUrl != null && !accessUrl.isBlank()
                ? accessUrl
                : baseUrl;
    }
}
