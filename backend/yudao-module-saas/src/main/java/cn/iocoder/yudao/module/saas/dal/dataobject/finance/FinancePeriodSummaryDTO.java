/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 账期收支聚合的查询投影（**不是表映射**）
 *
 * 结存归档列表要显示「归档值 vs 按凭证现算」的差异，逐行调 summarize 会变成
 * 每行一次聚合 + 一次把整月凭证捞进内存。这里用一条 GROUP BY 把整页的现算值取回来。
 */
@Data
public class FinancePeriodSummaryDTO {

    private Long deptId;

    /** 账期 YYYY-MM，由 to_char(pay_time, 'YYYY-MM') 得来 */
    private String period;

    /** 该账期有效凭证的收入合计 */
    private BigDecimal incomeTotal;

    /** 该账期有效凭证的支出合计 */
    private BigDecimal expenseTotal;

    /** 该账期有效凭证笔数 */
    private Integer voucherCount;
}
