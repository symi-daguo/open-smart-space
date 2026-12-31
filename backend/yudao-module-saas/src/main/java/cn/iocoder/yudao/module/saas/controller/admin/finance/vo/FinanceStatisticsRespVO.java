/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 收支统计 Response VO
 *
 * 同时服务两个场景：
 *   1. 收支登记页顶部统计卡（按当前筛选条件合计）
 *   2. 结存归档前的账期预览（period 维度的合计）
 */
@Schema(description = "管理后台 - 收支统计 Response VO")
@Data
public class FinanceStatisticsRespVO {

    @Schema(description = "收入合计", example = "128000.00")
    private BigDecimal incomeTotal = BigDecimal.ZERO;

    @Schema(description = "支出合计", example = "76000.00")
    private BigDecimal expenseTotal = BigDecimal.ZERO;

    @Schema(description = "结余 = 收入 - 支出", example = "52000.00")
    private BigDecimal balanceAmount = BigDecimal.ZERO;

    @Schema(description = "有效凭证笔数（不含已冲正）", example = "42")
    private Integer voucherCount = 0;
}
