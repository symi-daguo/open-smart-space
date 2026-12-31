/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 结存归档 Response VO")
@Data
public class FinanceBalanceRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "账期 YYYY-MM")
    private String period;

    @Schema(description = "当月收入合计")
    private BigDecimal incomeTotal;

    @Schema(description = "当月支出合计")
    private BigDecimal expenseTotal;

    @Schema(description = "当月结存")
    private BigDecimal balanceAmount;

    @Schema(description = "凭证笔数")
    private Integer voucherCount;

    @Schema(description = "状态：0 未归档（含已撤销归档） 1 已归档")
    private Integer status;

    @Schema(description = "账期是否已结束（未结束不可归档，re-archive 可用于当月重算）")
    private Boolean periodEnded;

    @Schema(description = "按当前凭证重算的收入合计")
    private BigDecimal currentIncomeTotal;

    @Schema(description = "按当前凭证重算的支出合计")
    private BigDecimal currentExpenseTotal;

    @Schema(description = "按当前凭证重算的结存")
    private BigDecimal currentBalanceAmount;

    @Schema(description = "收入差额（归档值 - 现算值），status=0 时前端显示 —")
    private BigDecimal diffIncome;

    @Schema(description = "支出差额（归档值 - 现算值）")
    private BigDecimal diffExpense;

    @Schema(description = "结存差额（归档值 - 现算值）")
    private BigDecimal diffBalance;

    @Schema(description = "归档时间")
    private LocalDateTime archivedTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
