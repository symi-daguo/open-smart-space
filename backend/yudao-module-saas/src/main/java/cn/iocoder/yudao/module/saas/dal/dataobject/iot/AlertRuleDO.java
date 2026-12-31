/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 告警规则 DO
 *
 * 一条规则 = 「监控什么」+「什么算异常」+「怎么通知」。
 * 三种类型共用一张表，而不是三张表或三个 DO：
 *   1 实例离线 / 2 设备离线 / 3 设备数值阈值 —— 它们的差别只有「判据」，
 *   通知、去重、事件落库、页面 CRUD 完全一样，拆表只会让扫描逻辑写三遍。
 *
 * 两个 PG 强类型点：
 *   - "operator" 必须加双引号：OPERATOR 是 PostgreSQL 保留字（建表 SQL 里同理），
 *     不加引号查询直接语法错误；
 *   - threshold 用 BigDecimal 而不是 Double：numeric 列 + 温度/功率这类值，
 *     用 double 会出现 29.999999 判不进 >= 30 的问题。
 *
 * 继承 TenantBaseDO：规则是可改可删的配置，需要 update_time / deleted，
 * 租户条件由 TenantLineInnerInterceptor 自动补，不要手写 tenant_id。
 */
@TableName("iot_alert_rule")
@Data
@EqualsAndHashCode(callSuper = true)
public class AlertRuleDO extends TenantBaseDO {

    /** 类型：实例离线 */
    public static final int TYPE_INSTANCE_OFFLINE = 1;
    /** 类型：设备离线 */
    public static final int TYPE_DEVICE_OFFLINE = 2;
    /** 类型：设备数值阈值 */
    public static final int TYPE_DEVICE_THRESHOLD = 3;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则名，同租户内唯一（uk_iot_alert_rule_name） */
    private String name;

    /** 1 实例离线 2 设备离线 3 设备数值阈值 */
    private Integer type;

    /**
     * 监控对象
     *   type=1 → iot_ha_instance.id
     *   type=2/3 → iot_device.id
     *   NULL → 全部（扫描任务会展开成逐个对象判断）
     */
    private Long targetId;

    /** 比较符，仅 type=3：gt / gte / lt / lte / eq */
    @TableField("\"operator\"")
    private String operator;

    /** 阈值，仅 type=3。numeric(18,4) */
    private BigDecimal threshold;

    /** 事件级别：1 提醒 2 警告 3 严重 */
    private Integer level;

    /** 是否启用。停用 = 保留配置但不产生事件 */
    private Boolean enabled;

    /** 通知渠道：1 群机器人 Webhook */
    private Integer notifyChannel;

    private String remark;

}
