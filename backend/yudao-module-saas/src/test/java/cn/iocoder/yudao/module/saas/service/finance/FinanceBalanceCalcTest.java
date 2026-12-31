/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 财务流水余额计算单测。
 *
 * <p>锁死三个语义（改错任何一个都应该红）：
 * <ol>
 *   <li>收入 → 余额增加；</li>
 *   <li>支出 → 余额减少；</li>
 *   <li>冲正 → 方向相反、金额不变（冲正不是「负数金额」）。</li>
 * </ol>
 * 外加空值边界：金额/上一条余额为 null 时按 0 处理，业务类型为 null 时保守按支出。
 */
class FinanceBalanceCalcTest {

    @Test
    @DisplayName("收入：余额增加")
    void incomeAdds() {
        int dir = FinanceBalanceCalc.resolveDirection(1, false);
        assertEquals(FinanceBalanceCalc.DIRECTION_IN, dir);
        assertEquals(new BigDecimal("150.00"),
                FinanceBalanceCalc.calcBalanceAfter(new BigDecimal("100.00"), new BigDecimal("50.00"), dir));
    }

    @Test
    @DisplayName("支出：余额减少")
    void expenseSubtracts() {
        int dir = FinanceBalanceCalc.resolveDirection(2, false);
        assertEquals(FinanceBalanceCalc.DIRECTION_OUT, dir);
        assertEquals(new BigDecimal("50.00"),
                FinanceBalanceCalc.calcBalanceAfter(new BigDecimal("100.00"), new BigDecimal("50.00"), dir));
    }

    @Test
    @DisplayName("冲正：方向相反、金额不变")
    void reverseFlipsDirectionKeepsAmount() {
        // 一笔收入冲正后方向变支出，余额回到冲正前
        int dir = FinanceBalanceCalc.resolveDirection(1, true);
        assertEquals(FinanceBalanceCalc.DIRECTION_OUT, dir);
        assertEquals(new BigDecimal("100.00"),
                FinanceBalanceCalc.calcBalanceAfter(new BigDecimal("150.00"), new BigDecimal("50.00"), dir));
    }

    @Test
    @DisplayName("边界：金额为 null 按 0")
    void nullAmountIsZero() {
        assertEquals(new BigDecimal("100.00"),
                FinanceBalanceCalc.calcBalanceAfter(new BigDecimal("100.00"), null, FinanceBalanceCalc.DIRECTION_IN));
    }

    @Test
    @DisplayName("边界：上一条余额为 null 按 0（首笔流水）")
    void nullLastBalanceIsZero() {
        assertEquals(new BigDecimal("50.00"),
                FinanceBalanceCalc.calcBalanceAfter(null, new BigDecimal("50.00"), FinanceBalanceCalc.DIRECTION_IN));
        assertEquals(new BigDecimal("-50.00"),
                FinanceBalanceCalc.calcBalanceAfter(null, new BigDecimal("50.00"), FinanceBalanceCalc.DIRECTION_OUT));
    }

    @Test
    @DisplayName("边界：业务类型为 null 保守按支出")
    void nullBizTypeIsExpense() {
        assertEquals(FinanceBalanceCalc.DIRECTION_OUT, FinanceBalanceCalc.resolveDirection(null, false));
    }
}
