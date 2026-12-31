/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import java.math.BigDecimal;

/**
 * 财务流水余额计算（纯函数，不依赖 Spring / 数据库，可直接单测）。
 *
 * <p>从 {@link VoucherServiceImpl#recordFlow} 抽出来，原因：余额连续性
 * （新余额 = 上一条 balance_after ± 本笔金额）和冲正方向判定是「钱」的核心算法，
 * 之前内联在方法里，改错方向判断没有任何测试能兜住。抽成纯函数后，
 * {@code FinanceBalanceCalcTest} 用 3 个 case 锁死语义：
 * 收入加、支出减、冲正方向相反金额不变。
 */
public final class FinanceBalanceCalc {

    /** 流水方向：收入（记账时余额增加） */
    public static final int DIRECTION_IN = 1;
    /** 流水方向：支出（记账时余额减少） */
    public static final int DIRECTION_OUT = 2;

    /** 业务类型：收入。与方向 DIRECTION_IN 数值相同，但语义不同——前者是凭证业务类型，后者是流水方向。 */
    private static final int BIZ_INCOME = 1;

    private FinanceBalanceCalc() {
    }

    /**
     * 由「凭证业务类型 + 是否冲正」推导本笔流水的方向。
     *
     * @param bizType 凭证业务类型（1=收入，其余=支出；null 保守按支出处理，与原逻辑一致）
     * @param reverse 是否冲正（冲正 = 方向相反、金额相同的一笔反向流水）
     * @return {@link #DIRECTION_IN} 或 {@link #DIRECTION_OUT}
     */
    public static int resolveDirection(Integer bizType, boolean reverse) {
        int direction = Integer.valueOf(BIZ_INCOME).equals(bizType) ? DIRECTION_IN : DIRECTION_OUT;
        return reverse ? opposite(direction) : direction;
    }

    /**
     * 新余额 = 上一条余额 ± 本笔金额。
     *
     * <p>金额恒为正数（方向由 {@code direction} 表达，冲正不是「负数金额」而是
     * 「方向相反、金额相同」的另一笔，保证流水表每行都能独立读懂）。
     *
     * @param lastBalance 该部门最后一条流水的 balance_after（可为 null，按 0 处理）
     * @param amount      本笔金额（恒为正数；可为 null，按 0 处理）
     * @param direction   {@link #DIRECTION_IN} 或 {@link #DIRECTION_OUT}
     * @return 新余额
     */
    public static BigDecimal calcBalanceAfter(BigDecimal lastBalance, BigDecimal amount, int direction) {
        BigDecimal base = lastBalance == null ? BigDecimal.ZERO : lastBalance;
        BigDecimal safe = amount == null ? BigDecimal.ZERO : amount;
        return direction == DIRECTION_IN ? base.add(safe) : base.subtract(safe);
    }

    private static int opposite(int direction) {
        return direction == DIRECTION_IN ? DIRECTION_OUT : DIRECTION_IN;
    }
}
