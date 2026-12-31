/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI 用量汇总 Response VO（GET /saas/ai/usage/summary）。
 */
@Schema(description = "AI 用量汇总 Response VO")
@Data
public class AiUsageSummaryRespVO {

    @Schema(description = "记录总条数")
    private Long totalCount;

    @Schema(description = "总 token 数")
    private Long totalTokens;

    @Schema(description = "总费用（元）")
    private BigDecimal totalAmount;

    @Schema(description = "成功条数")
    private Long successCount;

    @Schema(description = "失败条数（含降级）")
    private Long failCount;

    @Schema(description = "按场景分组")
    private List<SceneItem> byScene;

    @Schema(description = "按天分组")
    private List<DayItem> byDay;

    @Schema(description = "按板块汇总（由场景/工具前缀映射板块）")
    private List<ModuleItem> byModule;

    @Data
    public static class SceneItem {
        @Schema(description = "业务场景")
        private String scene;
        @Schema(description = "条数")
        private Long count;
        @Schema(description = "token 数")
        private Long tokens;
        @Schema(description = "费用（元）")
        private BigDecimal amount;
    }

    @Data
    public static class ModuleItem {
        @Schema(description = "板块编码，未归属为 other")
        private String module;
        @Schema(description = "板块名称")
        private String moduleName;
        @Schema(description = "调用次数")
        private Long count;
        @Schema(description = "总 token")
        private Long tokens;
        @Schema(description = "总费用")
        private BigDecimal amount;
    }

    @Data
    public static class DayItem {
        @Schema(description = "日期，yyyy-MM-dd")
        private String day;
        @Schema(description = "条数")
        private Long count;
        @Schema(description = "token 数")
        private Long tokens;
        @Schema(description = "费用（元）")
        private BigDecimal amount;
    }
}
