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
 * 工作台 Response VO
 *
 * 老板打开首页第一眼要看到的是「这个月赚了多少」，不是「设备在线率」。
 * 所以这 11 个数字按经营顺序排：先钱（收入 / 成本 / 毛利 / 毛利率），
 * 再业务量（签约客户 / 新开项目），再待办（待审采购 / 待处理售后），
 * 最后资产与设备（库存总值 / 设备在线）。
 *
 * 字段全部非 null：前端不用写 `?? 0`，0 就是 0，缺数据也是 0。
 * 唯一可能「算不出来」的是毛利率（收入为 0），这时给 0.0 而不是 null ——
 * null 在图表上会断线，0 只是显示 0%。
 */
@Schema(description = "管理后台 - 工作台 Response VO")
@Data
public class StatsDashboardRespVO {

    @Schema(description = "本月实收（fin_voucher 收入凭证合计，不含已冲正）", example = "125000.00")
    private BigDecimal monthRevenue = BigDecimal.ZERO;

    @Schema(description = "本月成本（支出凭证合计，不含已冲正）", example = "82000.00")
    private BigDecimal monthCost = BigDecimal.ZERO;

    @Schema(description = "本月收支结余 = 实收 - 支出，可能为负数（口径含期间费用，与方案毛利不同）", example = "43000.00")
    private BigDecimal monthGrossProfit = BigDecimal.ZERO;

    @Schema(description = "收支结余率（百分比，保留 1 位小数；实收为 0 时是 0）", example = "34.4")
    private BigDecimal monthGrossRate = BigDecimal.ZERO;

    @Schema(description = "本月新增签约客户数（客户 crm_customer.status = 3 且客户创建于本月；"
            + "与工作台「累计签约客户」不是同一口径）", example = "8")
    private Long monthSigned = 0L;

    @Schema(description = "本月新开项目数（不含已作废）", example = "5")
    private Long monthProjects = 0L;

    @Schema(description = "待审核采购单数（pur_order.status = 2）", example = "3")
    private Long pendingPurchase = 0L;

    @Schema(description = "库存总值（在库数量 × 加权成本价）", example = "286000.00")
    private BigDecimal stockValue = BigDecimal.ZERO;

    @Schema(description = "待处理售后数；售后表不可用时为 0（不报错）", example = "0")
    private Long pendingAftersale = 0L;

    @Schema(description = "在线设备数（iot_device.available = true）", example = "320")
    private Long deviceOnline = 0L;

    @Schema(description = "设备总数", example = "342")
    private Long deviceTotal = 0L;

    @Schema(description = "近 6 个月收支趋势（含本月，缺月补 0）")
    private List<StatsCommonVO.MonthFinance> trend;
}
