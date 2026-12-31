/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 财务统计 Response VO
 *
 * 与「财务管理 → 收支登记」页的月报口径一致：只看 status = 0（已记账），
 * 按 pay_time（收付款时间）归月，不看 create_time（录单时间）。
 * 一张 10 月底打款、11 月才补录的凭证，账要记在 10 月。
 */
@Schema(description = "管理后台 - 财务统计 Response VO")
@Data
public class StatsFinanceRespVO {

    @Schema(description = "区间内收入合计", example = "125000.00")
    private BigDecimal revenue = BigDecimal.ZERO;

    @Schema(description = "区间内支出合计", example = "82000.00")
    private BigDecimal cost = BigDecimal.ZERO;

    @Schema(description = "区间内收支结余 = 收入 - 支出，可能为负", example = "43000.00")
    private BigDecimal grossProfit = BigDecimal.ZERO;

    @Schema(description = "结余率（百分比，保留 1 位；收入为 0 时是 0）", example = "34.4")
    private BigDecimal grossRate = BigDecimal.ZERO;

    @Schema(description = "近 6 个月收支趋势（固定自然月，缺月补 0）")
    private List<StatsCommonVO.MonthFinance> trend;

    @Schema(description = "按收支分类 TOP 10（fin_voucher 没有分类表，用 income_type / expense_type 字符串）")
    private List<StatsCommonVO.CodeCount> byCategory;

}
