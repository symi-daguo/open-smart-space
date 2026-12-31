/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文档校验结果（POST /saas/plan/agent/validate）
 *
 * <p>{@code ok} = 一条 ERROR 都没有。WARN 不影响 ok。
 *
 * <p>{@code stats} 用 Map 而不是强类型：它是给 Agent 做「我到底交了多少东西」的快速核对，
 * 加一个计数不该逼着改 VO（也避免每加一个统计项就要改前端/脚本的解析）。
 */
@Schema(description = "管理后台 - Agent 文档校验结果")
@Data
public class PlanAgentValidateRespVO {

    @Schema(description = "是否通过（没有任何 ERROR）")
    private Boolean ok;

    @Schema(description = "问题列表（ERROR / WARN）")
    private List<PlanAgentIssueVO> issues = new ArrayList<>();

    @Schema(description = "统计：房间/墙/开口/点位数量、错误与警告条数、批量校验的产品与设备数")
    private Map<String, Object> stats = new LinkedHashMap<>();
}
