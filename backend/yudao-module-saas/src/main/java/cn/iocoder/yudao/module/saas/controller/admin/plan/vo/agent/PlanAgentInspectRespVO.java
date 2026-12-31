/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 反向导出（GET /saas/plan/agent/inspect）
 *
 * <p>继承 {@link PlanAgentDocReqVO}，所以 {@code plan / floorplan / rooms / walls / items}
 * 与 apply 的入参**同构** —— Agent 可以 inspect → 改文档 → apply(mode=replace) 做增量修订。
 *
 * <p>key 的生成规则固定为 {@code room-{id}} / {@code wall-{id}} / {@code item-{id}}，
 * merge 模式正是靠这个前缀 + 数字后缀识别「这是库里已有的哪一行」。
 *
 * <p>{@code warnings} 用来暴露「导出的不是全量」这类信息（例如方案有多张户型图时，
 * 只导出房间最多的那一张）—— 静默截断比报错更危险。
 */
@Schema(description = "管理后台 - Agent 反向导出的设计文档")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanAgentInspectRespVO extends PlanAgentDocReqVO {

    @Schema(description = "方案编号（回填用）")
    private Long planId;

    @Schema(description = "导出的户型图编号")
    private Long floorplanId;

    @Schema(description = "方案下户型图总数；>1 表示只导出了其中一张")
    private Integer floorplanCount;

    @Schema(description = "导出统计")
    private Map<String, Object> stats = new LinkedHashMap<>();

    @Schema(description = "导出过程中的提示（如多楼层只导出第一层、多边形解析失败）")
    private List<String> warnings = new ArrayList<>();
}
