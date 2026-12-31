/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.core;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.module.saas.framework.wanshifu.core.WanshifuStatusMapper.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 万师傅状态映射单测。
 *
 * <p>重点不是"映射对不对"，而是<b>乱序和冻结的处理</b>——
 * 回调乱序是真实存在的（网络重试），一次错就能把已结算的工单改回施工中。
 */
class WanshifuStatusMapperTest {

    @Test
    @DisplayName("文档里的可改状态节点全部映射正确")
    void toLocalStatus_knownValues() {
        // 下单阶段
        assertEquals(LOCAL_PENDING, toLocalStatus("user_order_create"));
        // 等待指派
        assertEquals(LOCAL_PENDING, toLocalStatus("wait_appoint"));
        assertEquals(LOCAL_PENDING, toLocalStatus("cancel_quote"));
        assertEquals(LOCAL_PENDING, toLocalStatus("order_mark"));
        // 已指派
        assertEquals(LOCAL_ASSIGNED, toLocalStatus("wait_pay"));
        assertEquals(LOCAL_ASSIGNED, toLocalStatus("wait_reserve_customer"));
        assertEquals(LOCAL_ASSIGNED, toLocalStatus("enterprise_order_sp"));
        assertEquals(LOCAL_ASSIGNED, toLocalStatus("order_change_grab"));
        // 施工中
        assertEquals(LOCAL_WORKING, toLocalStatus("reserve_customer"));
        assertEquals(LOCAL_WORKING, toLocalStatus("logistics_sign"));
        assertEquals(LOCAL_WORKING, toLocalStatus("goods_accept"));
        assertEquals(LOCAL_WORKING, toLocalStatus("wait_serve_complete"));
        // 完工 / 结算 / 关闭
        assertEquals(LOCAL_FINISHED, toLocalStatus("serve_complete"));
        assertEquals(LOCAL_SETTLED, toLocalStatus("order_finish"));
        assertEquals(LOCAL_CANCELLED, toLocalStatus("order_cancel"));
    }

    @Test
    @DisplayName("只记日志的节点不改状态（退款/投诉/加急/挂起等 13 个）")
    void toLocalStatus_nonStateNodes() {
        for (String node : new String[]{"refund_pass", "refund_refuse", "urgent_result",
                "complaint_result", "master_hang_order", "regulate_sub_order_fee"}) {
            assertNull(toLocalStatus(node), node + " 不该改状态");
            assertTrue(WanshifuStatusMapper.NON_STATE_NODES.contains(node), node + " 应在 NON_STATE_NODES 里");
        }
    }

    @Test
    @DisplayName("未知状态返回 null，不改本地状态（平台新增状态时不会污染数据）")
    void toLocalStatus_unknownReturnsNull() {
        assertNull(toLocalStatus("some_new_status_2027"));
        assertNull(toLocalStatus(null));
        assertNull(toLocalStatus(""));
        assertNull(toLocalStatus("   "));
    }

    @Test
    @DisplayName("状态带空格也能识别（回调字段偶发空白）")
    void toLocalStatus_trimmed() {
        assertEquals(LOCAL_WORKING, toLocalStatus("  wait_serve_complete  "));
    }

    @Test
    @DisplayName("正常推进：待派 → 已派 → 施工 → 完工 → 结算")
    void shouldAdvance_normalFlow() {
        assertTrue(shouldAdvance(LOCAL_PENDING, LOCAL_ASSIGNED));
        assertTrue(shouldAdvance(LOCAL_ASSIGNED, LOCAL_WORKING));
        assertTrue(shouldAdvance(LOCAL_WORKING, LOCAL_FINISHED));
        assertTrue(shouldAdvance(LOCAL_FINISHED, LOCAL_SETTLED));
    }

    @Test
    @DisplayName("乱序回退被拒：完工后收到「上门签到」不能倒回施工中")
    void shouldAdvance_rejectsRegression() {
        assertFalse(shouldAdvance(LOCAL_FINISHED, LOCAL_WORKING),
                "这就是回调乱序的真实场景：serve_complete 先到，wait_serve_complete 后到");
        assertFalse(shouldAdvance(LOCAL_WORKING, LOCAL_ASSIGNED));
        assertFalse(shouldAdvance(LOCAL_ASSIGNED, LOCAL_PENDING));
    }

    @Test
    @DisplayName("同状态重复推送不改（幂等）")
    void shouldAdvance_idempotent() {
        assertFalse(shouldAdvance(LOCAL_WORKING, LOCAL_WORKING));
        assertFalse(shouldAdvance(LOCAL_SETTLED, LOCAL_SETTLED));
    }

    @Test
    @DisplayName("已结算冻结：任何回调都不能改")
    void shouldAdvance_settledIsFrozen() {
        assertFalse(shouldAdvance(LOCAL_SETTLED, LOCAL_PENDING));
        assertFalse(shouldAdvance(LOCAL_SETTLED, LOCAL_WORKING));
        assertFalse(shouldAdvance(LOCAL_SETTLED, LOCAL_FINISHED));
        assertFalse(shouldAdvance(LOCAL_SETTLED, LOCAL_CANCELLED),
                "已结算的单被作废会导致账目对不上，必须拒绝");
    }

    @Test
    @DisplayName("作废：未结算时允许，已作废后不能被正常状态拉回")
    void shouldAdvance_cancelRules() {
        assertTrue(shouldAdvance(LOCAL_PENDING, LOCAL_CANCELLED));
        assertTrue(shouldAdvance(LOCAL_WORKING, LOCAL_CANCELLED));
        assertFalse(shouldAdvance(LOCAL_CANCELLED, LOCAL_PENDING));
        assertFalse(shouldAdvance(LOCAL_CANCELLED, LOCAL_WORKING),
                "作废后师傅又推了施工节点，不能复活工单");
    }

    @Test
    @DisplayName("未知状态(null) 一律不推进")
    void shouldAdvance_nullNewStatus() {
        assertFalse(shouldAdvance(LOCAL_WORKING, null));
    }

    @Test
    @DisplayName("本地状态为空时直接采用（首次回调）")
    void shouldAdvance_nullCurrent() {
        assertTrue(shouldAdvance(null, LOCAL_ASSIGNED));
    }
}
