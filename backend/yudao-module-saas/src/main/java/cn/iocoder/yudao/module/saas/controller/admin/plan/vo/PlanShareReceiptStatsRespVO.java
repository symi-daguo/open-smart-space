/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 方案分享回执统计 Response VO
 *
 * <p><b>方案确认率（C3 口径）</b> = {@code confirmedPlanTotal ÷ sharedPlanTotal × 100%}：
 * 有客户「确认方案」回执的方案数 ÷ 已发出分享链接的方案数（不含未分享的方案，也不含模板）。
 * 另外给出链接级 {@code confirmedShareTotal ÷ shareTotal} 与回执分类计数，供复盘使用。
 */
@Schema(description = "方案分享回执统计 Response VO")
@Data
public class PlanShareReceiptStatsRespVO {

    @Schema(description = "限定方案编号（不传时为当前账号数据范围内的全店口径）")
    private Long planId;

    @Schema(description = "数据范围内的方案总数（不含模板）")
    private Integer planTotal;

    @Schema(description = "已发出分享的方案数（至少有一条有效分享链接）")
    private Integer sharedPlanTotal;

    @Schema(description = "已收到客户确认回执的方案数")
    private Integer confirmedPlanTotal;

    @Schema(description = "方案确认率（%，1 位小数）= 已确认方案数 ÷ 已分享方案数 × 100；分母为 0 时为 0")
    private BigDecimal confirmRate;

    @Schema(description = "有效分享链接数（未撤销）")
    private Integer shareTotal;

    @Schema(description = "已确认的分享链接数（至少收到一条「确认方案」回执）")
    private Integer confirmedShareTotal;

    @Schema(description = "分享链接累计打开次数（view_count 之和）")
    private Integer viewTotal;

    @Schema(description = "回执总数")
    private Integer receiptTotal;

    @Schema(description = "待处理回执数")
    private Integer pendingReceiptTotal;

    @Schema(description = "各类型回执数量")
    private List<TypeCount> byType = new ArrayList<>();

    @Schema(description = "按类型计数")
    @Data
    public static class TypeCount {

        @Schema(description = "回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通")
        private Integer receiptType;

        @Schema(description = "回执类型名称")
        private String typeName;

        @Schema(description = "数量")
        private Integer count;
    }
}