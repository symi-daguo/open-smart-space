/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一次交付的结果（POST /saas/plan/agent/apply）
 *
 * <p>{@code idMap} 是给 Agent 的「字符串 key → 真实主键」映射：
 * 文档里用 key 引用（items[].roomKey / openings[].wallKey），落库后这些 id 由服务端生成，
 * 不返回的话 Agent 后续想按 id 操作（比如单独改某个点位的坐标）就只能靠 inspect 反查。
 */
@Schema(description = "管理后台 - Agent 交付结果")
@Data
public class PlanAgentApplyRespVO {

    @Schema(description = "方案编号")
    private Long planId;

    @Schema(description = "户型图编号")
    private Long floorplanId;

    @Schema(description = "本次写入的行数（merge 模式下只统计新增）")
    private Created created = new Created();

    @Schema(description = "key → 真实 id 映射：roomKeys / wallKeys")
    private Map<String, Map<String, Long>> idMap = new LinkedHashMap<>();

    @Schema(description = "落库后的端到端自检（与 GET /verify 同一套检查）")
    private PlanAgentVerifyRespVO verify;

    @Schema(description = "写入行数")
    @Data
    public static class Created {
        private Integer rooms = 0;
        private Integer walls = 0;
        private Integer openings = 0;
        private Integer items = 0;
    }
}
