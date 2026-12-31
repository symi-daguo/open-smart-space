/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 告警事件 DO（纯日志表）
 *
 * 为什么**不继承** TenantBaseDO（与项目里其它业务表不同，也和本模块的 AlertRuleDO 不同）：
 *   iot_alert_event 表只有 create_time，没有 update_time / deleted / updater。
 *   基类会把这些列无条件写进 INSERT 并给 SELECT 拼上 `deleted = 0`，
 *   而这三列在表里根本不存在 —— 一旦继承，运行期每一条告警都插不进去。
 *   所以这里和 agent_audit 的 AgentAuditDO 保持同样的写法（纯日志表用普通 DO）。
 *
 * 那租户隔离怎么办？
 *   TenantLineInnerInterceptor 是在 SQL 层补 tenant_id 的，和 DO 有没有 tenantId 字段无关。
 *   这里**故意不声明** tenantId：一旦 DO 里有个 null 的 tenantId，
 *   INSERT 会带上 tenant_id = null，反而撞 NOT NULL 约束（agent_audit 踩过同样的坑）。
 *
 * 只增不改不删：不提供修改/删除接口，改了就失去了「当时发生了什么」的证据。
 */
@TableName("iot_alert_event")
@Data
public class AlertEventDO {

    /** 事件对象类型：实例 */
    public static final int OBJECT_TYPE_INSTANCE = 1;
    /** 事件对象类型：设备 */
    public static final int OBJECT_TYPE_DEVICE = 2;

    /** 通知状态：无需通知（规则没开通知渠道） */
    public static final int NOTIFY_NONE = 0;
    /** 通知状态：已发送 */
    public static final int NOTIFY_SENT = 1;
    /** 通知状态：未配置 webhook */
    public static final int NOTIFY_NOT_CONFIGURED = 2;
    /** 通知状态：发送失败 */
    public static final int NOTIFY_FAILED = 3;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 命中的规则编号 */
    private Long ruleId;

    /** 规则名（冗余，规则改名/删除后历史事件仍能自解释） */
    private String ruleName;

    /** 1 实例 2 设备 */
    private Integer objectType;

    /** 对象编号：实例 id 或设备 id */
    private Long objectId;

    /** 对象名：实例名 / 设备名（冗余，同上） */
    private String objectName;

    /** 1 提醒 2 警告 3 严重 */
    private Integer level;

    /** 给人看的一句话 */
    private String message;

    /** 触发时的实际取值 */
    private String triggerValue;

    /** 0 无需通知 1 已发送 2 未配置 3 发送失败 */
    private Integer notifyStatus;

    /** 通知失败原因 */
    private String notifyError;

    /** 发生时间。表里没有 update_time，时间线只有这一列 */
    @Schema(description = "发生时间")
    private LocalDateTime createTime;

}
