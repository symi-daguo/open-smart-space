/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 场景触发自检结果 VO
 *
 * 这个 VO 同时是「手动自检接口的返回值」和「定时任务内部一次判断的载体」：
 * 两者要回答的是同一件事 —— 条件成不成立、为什么、有没有真发下去。
 * 分开写两份结构只会让两边对不上。
 */
@Schema(description = "管理后台 - 场景触发自检 Response VO")
@Data
public class SceneTriggerCheckRespVO {

    @Schema(description = "场景编号")
    private Long sceneId;
    @Schema(description = "场景名称")
    private String sceneName;

    @Schema(description = "触发类型", example = "state_threshold")
    private String triggerType;
    @Schema(description = "被观察的实体", example = "sensor.ke_ting_wen_du")
    private String entityId;
    @Schema(description = "条件描述", example = "sensor.ke_ting_wen_du >= 30")
    private String condition;

    @Schema(description = "HA 实例编号", example = "1")
    private Long instanceId;
    @Schema(description = "本次读到的原始状态值", example = "31.2")
    private String currentValue;

    @Schema(description = "阈值是否成立（不考虑持续时长与冷却）")
    private Boolean matched;
    @Schema(description = "已持续满足的秒数")
    private Long heldSeconds;
    @Schema(description = "要求持续满足的秒数")
    private Integer forSeconds;
    @Schema(description = "冷却剩余秒数，0 表示不在冷却中")
    private Integer cooldownRemainSeconds;

    @Schema(description = "是否可以触发（持续时长、冷却都过关）")
    private Boolean ready;
    @Schema(description = "是否真的下发了")
    private Boolean fired;
    @Schema(description = "判断结果说明，未触发时写清原因")
    private String reason;

    @Schema(description = "本次下发记录编号（fired=true 时才有）")
    private Long dispatchId;
    @Schema(description = "本次判断时间")
    private LocalDateTime checkTime;

}
