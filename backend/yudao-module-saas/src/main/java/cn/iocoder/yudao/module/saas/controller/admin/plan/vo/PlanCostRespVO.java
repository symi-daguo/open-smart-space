/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 方案成本核算 Response VO
 *
 * 两个接口共用：
 *   GET /saas/plan/cost?id=      → 带 items / warnings，用于详情页的成本卡片
 *   GET /saas/plan/cost/page     → 只用上面那几个汇总字段，items 为 null
 * 分开两个 VO 会把 8 个汇总字段抄两遍，不如复用一个。
 *
 * 口径说明（前端展示文案要对齐）：
 *   costAmount  = Σ 成本价 × 数量（赠品也算）
 *   grossProfit = finalAmount - costAmount
 *   grossRate   = grossProfit / finalAmount × 100
 *                 实收为 0 或成本为 0 时返回 null —— 不能给 Infinity，也不能给 100%
 *                 （成本 0 通常是没维护成本价，100% 的毛利率是假象）
 */
@Schema(description = "管理后台 - 方案成本核算 Response VO")
@Data
public class PlanCostRespVO {

    private Long planId;
    private String planNo;
    private String planName;
    /** 项目名称（方案列表页直接复用这个接口，缺了它列表要少一列） */
    private String projectName;
    /** 折扣率（0.85 = 8.5 折），同样是为了让列表页不用再拼第二个接口 */
    private BigDecimal discount;
    private Long customerId;
    /** 客户姓名（分页接口联表填充） */
    private String customerName;
    private Integer status;
    private LocalDateTime createTime;

    /** 折前总额（市场价合计） */
    private BigDecimal totalAmount;
    /** 实收（折后 + 附加费） */
    private BigDecimal finalAmount;
    /** 成本合计 */
    private BigDecimal costAmount;
    /** 毛利 = 实收 - 成本 */
    private BigDecimal grossProfit;
    /** 毛利率（%），实收或成本为 0 时为 null */
    private BigDecimal grossRate;

    /** 成本价未维护的明细行数，> 0 说明这个方案的毛利不准 */
    private Integer staleCount;

    /** 明细（仅单方案接口返回） */
    private List<ItemVO> items;
    /** 提示语（仅单方案接口返回） */
    private List<String> warnings;

    @Schema(description = "方案成本明细行")
    @Data
    public static class ItemVO {

        private Long productId;
        private String productName;
        private String productModel;
        private Integer quantity;

        /** 单件成本；成本价未维护时为 null，前端显示「—」 */
        private BigDecimal costPrice;
        /** 成本小计 = 成本价 × 数量（赠品行也有值） */
        private BigDecimal costAmount;

        /** 折后单价 */
        private BigDecimal finalPrice;
        /** 折后金额 */
        private BigDecimal amount;

        /** 单行毛利 = 折后金额 - 成本小计（赠品行一定为负） */
        private BigDecimal grossProfit;
        /** 单行毛利率（%），折后金额或成本小计为 0 时为 null */
        private BigDecimal grossRate;

        private Boolean isGift;
        /** 成本价缺失或为 0：这一行的毛利不可信 */
        private Boolean priceIsStale;
    }
}
