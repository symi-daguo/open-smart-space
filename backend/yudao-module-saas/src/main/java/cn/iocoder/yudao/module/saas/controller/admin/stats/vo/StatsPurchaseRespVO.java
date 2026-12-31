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
 * 采购统计 Response VO
 *
 * 已取消（status = 5）的采购单不进金额统计：它从来没真正发生过，
 * 算进去会让「采购花了多少钱」虚高，财务对账时找不到对应的钱。
 * 草稿（status = 1）保留 —— 草稿是「正在谈」，老板要看得到在途的量。
 */
@Schema(description = "管理后台 - 采购统计 Response VO")
@Data
public class StatsPurchaseRespVO {

    @Schema(description = "区间内采购单数", example = "36")
    private Long total = 0L;

    @Schema(description = "区间内采购总金额（不含已取消）", example = "486000.00")
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Schema(description = "按状态分组（1 草稿 2 待审核 3 已审核 4 已入库 5 已取消）")
    private List<StatsCommonVO.CodeCount> byStatus;

    @Schema(description = "供应商 TOP 10（按采购金额倒序）")
    private List<StatsCommonVO.CodeCount> topSuppliers;

    @Schema(description = "近 6 个月采购金额趋势（固定自然月，缺月补 0）", example = "[{\"code\":\"yyyy-MM\",\"amount\":86000.00}]")
    private List<StatsCommonVO.CodeCount> monthlyTrend;

}
