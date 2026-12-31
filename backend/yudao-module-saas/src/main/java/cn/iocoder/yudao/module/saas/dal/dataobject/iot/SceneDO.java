/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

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
 * 场景模板 DO
 *
 * 一个场景 = 一串「按顺序执行」的设备动作，例如「回家」= 开玄关灯 → 等 500ms → 客厅灯调到 200 → 拉开窗帘。
 *
 * 两个 jsonb 字段（PG 强类型，必须 autoResultMap + JsonbTypeHandler，否则写入报
 * "column definition is of type jsonb but expression is of type character varying"）：
 *   definition —— {"actions":[{"entityId":"light.xxx","domain":"light","service":"turn_on",
 *                              "data":{"brightness":200},"delayMs":0}, ...]}
 *   variables  —— {"brightness":{"label":"亮度","type":"number","default":200}}
 *
 * 为什么动作放 jsonb 而不是建一张 iot_scene_action 子表：
 *   动作没有独立生命周期（不会单独查、单独改、单独统计），一个场景的动作永远是整存整取。
 *   子表在「保存时先删后插」还要处理顺序字段，收益为零。下发记录里 payload 也是同样结构，
 *   反而是「同构」的：definition 改过之后，看老 payload 仍然能还原当时到底下发了什么。
 */
@TableName(value = "iot_scene", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class SceneDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 场景名称，同租户内唯一（uk_iot_scene_name），如「回家模式」 */
    private String name;

    /** 分类：回家 / 离家 / 观影 / 睡眠 / 会客 / 自定义 */
    private String category;

    /** 场景说明，给业主看的一句话 */
    private String description;

    /** 动作定义，JSON 字符串（见类注释） */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String definition;

    /** 可变参数定义，JSON 字符串（可空：不需要参数化的场景不填） */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String variables;

    /** 0 草稿 1 已发布 2 已停用 */
    private Integer status;

    // ==================== 自动触发（iot-scene-trigger-schema.sql） ====================

    /**
     * 触发条件 JSON，NULL 表示只能手动下发
     *
     * 结构见 {@link cn.iocoder.yudao.module.saas.service.iot.trigger.TriggerCondition}：
     * {"type":"state_threshold","entityId":"sensor.x","operator":"gte","value":30,
     *  "forSeconds":300,"cooldownSeconds":600}
     *
     * 与 definition 一样走 jsonb（autoResultMap + JsonbTypeHandler），
     * 不加子表：条件只有一个，永远整存整取。
     */
    @TableField(value = "\"trigger\"", typeHandler = JsonbTypeHandler.class)
    private String trigger;

    /**
     * 最近一次「由触发条件自动下发」的时间
     *
     * 两个用途，别只当成展示字段：
     *   1. 冷却判断：lastFireTime + cooldownSeconds 之内不再触发；
     *   2. 多实例抢占：定时任务用带条件的 UPDATE 抢这一列，影响行数为 1 的进程才下发，
     *      靠数据库行锁保证两台机器不会各发一次（见 SceneMapper#claimTrigger）。
     */
    private LocalDateTime lastFireTime;

    /** 默认冷却秒数（触发条件里的 cooldownSeconds 优先，都没有则 0 = 每轮都可触发） */
    private Integer cooldownSeconds;

}
