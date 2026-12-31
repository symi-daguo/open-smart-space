/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.enrollment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 报名缴费状态推导单测。
 *
 * <p>前端只填「已缴金额」，payStatus 由后端推导。这里锁住边界：
 * 0 元、部分缴、缴满、超额、应缴未配置。
 */
class EduEnrollmentPayStatusTest {

    @Test
    @DisplayName("未缴 / 金额为 0 / 金额为空 → 未付")
    void unpaid() {
        assertEquals(0, EduEnrollmentServiceImpl.derivePayStatus(new BigDecimal("300"), null));
        assertEquals(0, EduEnrollmentServiceImpl.derivePayStatus(new BigDecimal("300"), BigDecimal.ZERO));
        assertEquals(0, EduEnrollmentServiceImpl.derivePayStatus(new BigDecimal("300"), new BigDecimal("-1")));
    }

    @Test
    @DisplayName("缴了一部分 → 部分缴费")
    void partial() {
        assertEquals(1, EduEnrollmentServiceImpl.derivePayStatus(new BigDecimal("300"), new BigDecimal("100")));
    }

    @Test
    @DisplayName("缴满或超额 → 已付")
    void paid() {
        assertEquals(2, EduEnrollmentServiceImpl.derivePayStatus(new BigDecimal("300"), new BigDecimal("300")));
        assertEquals(2, EduEnrollmentServiceImpl.derivePayStatus(new BigDecimal("300"), new BigDecimal("400")));
    }

    @Test
    @DisplayName("应缴为 0 或未配置 → 只要缴了钱就算已付")
    void noFeeConfigured() {
        assertEquals(2, EduEnrollmentServiceImpl.derivePayStatus(null, new BigDecimal("100")));
        assertEquals(2, EduEnrollmentServiceImpl.derivePayStatus(BigDecimal.ZERO, new BigDecimal("100")));
    }
}
