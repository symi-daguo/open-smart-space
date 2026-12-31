/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.core;

import java.util.Map;
import java.util.Set;

/**
 * 万师傅订单节点 → 本地派工单状态映射。
 *
 * <p>文档：<a href="https://www.apifox.cn/apidoc/project-949528/doc-802872">服务节点通知</a>
 * （文档列出 35 个节点，下面是完整覆盖）
 *
 * <p>本地状态（与前端 DISPATCH_STATUS 一致）：
 * <pre>
 * 1 待派单 · 2 已派单 · 3 施工中 · 4 已完工 · 5 已结算 · 6 已作废
 * </pre>
 *
 * <p><b>为什么很多节点故意不改状态</b>：
 * 退款、投诉、加急、挂起、子费用这些节点不改变"派工单走到哪一步"，
 * 硬塞一个状态进去只会让工单状态乱跳。它们照样落日志（原文留档），只是不改状态。
 *
 * <p><b>为什么必须做"不能回退"的判断</b>：
 * 万师傅的节点是**多条独立推送**，网络抖动和重试会导致乱序到达
 * （"服务完成"先到、"上门签到"后到）。直接按到达顺序覆盖，
 * 本地工单会被倒推回"施工中"，人工费结算也跟着错。
 */
public final class WanshifuStatusMapper {

    // 本地状态
    public static final int LOCAL_PENDING = 1;    // 待派单
    public static final int LOCAL_ASSIGNED = 2;   // 已派单
    public static final int LOCAL_WORKING = 3;    // 施工中
    public static final int LOCAL_FINISHED = 4;   // 已完工
    public static final int LOCAL_SETTLED = 5;    // 已结算
    public static final int LOCAL_CANCELLED = 6;  // 已作废

    /** 万师傅节点 → 本地状态。不在表里 = 不改状态 */
    private static final Map<String, Integer> MAPPING = Map.ofEntries(
            // ---------- 下单阶段 ----------
            // 订单创建结果：接口接收成功不代表下单成功，真正结果在这个节点
            // 成功仍是待派（等报价），失败由 Service 单独记错误、不改状态
            Map.entry("user_order_create", LOCAL_PENDING),

            // ---------- 等待指派 ----------
            Map.entry("wait_appoint", LOCAL_PENDING),            // 师傅报价（还没选人）
            Map.entry("cancel_quote", LOCAL_PENDING),            // 师傅取消报价
            Map.entry("order_mark", LOCAL_PENDING),              // 总包标记订单

            // ---------- 已指派（师傅定了） ----------
            Map.entry("wait_pay", LOCAL_ASSIGNED),               // 指派师傅 / 总包报价
            Map.entry("wait_reserve_customer", LOCAL_ASSIGNED),  // 用户支付 / 月结总包报价
            Map.entry("enterprise_order_sp", LOCAL_ASSIGNED),    // 总包指派师傅
            Map.entry("order_change_grab", LOCAL_ASSIGNED),      // 改派师傅

            // ---------- 施工中 ----------
            Map.entry("reserve_customer", LOCAL_WORKING),        // 师傅预约客户
            Map.entry("logistics_sign", LOCAL_WORKING),          // 师傅到物流点签收
            Map.entry("goods_accept", LOCAL_WORKING),            // 货物验收
            Map.entry("wait_serve_complete", LOCAL_WORKING),     // 师傅上门签到

            // ---------- 完工 ----------
            Map.entry("serve_complete", LOCAL_FINISHED),         // 服务完成

            // ---------- 结算 / 关闭 ----------
            Map.entry("order_finish", LOCAL_SETTLED),            // 交易完成
            Map.entry("order_cancel", LOCAL_CANCELLED)           // 订单关闭
    );

    /**
     * 明确「只记日志、不改状态」的节点。
     *
     * <p>列出来是为了让"哪些节点我们故意不处理"显式可见，而不是让人以为漏了。
     */
    public static final Set<String> NON_STATE_NODES = Set.of(
            "order_increase_cost",            // 子费用支付成功
            "order_increase_cost_failed",     // 子费用支付失败
            "regulate_sub_order_fee",         // 师傅申请增加费用
            "cancel_sub_order_fee",           // 师傅取消子费用
            "refund_refuse",                  // 拒绝退款
            "refund_pass",                    // 同意退款
            "urgent_result",                  // 加急结果
            "complaint_start_handle",         // 投诉开始处理
            "complaint_evidence_supply",      // 投诉补充举证
            "complaint_result",               // 投诉处理结果
            "complaint_compensation_finish",  // 投诉赔偿完成
            "complaint_pay_result",           // 投诉打款结果
            "master_hang_order"               // 师傅挂起订单
    );

    private WanshifuStatusMapper() {
    }

    /**
     * 万师傅节点 → 本地状态。
     *
     * @param orderStatus 万师傅回调里的 orderStatus
     * @return 本地状态；未知节点或"只记日志"的节点返回 {@code null}（调用方保持原状）
     */
    public static Integer toLocalStatus(String orderStatus) {
        if (orderStatus == null || orderStatus.isBlank()) {
            return null;
        }
        return MAPPING.get(orderStatus.trim());
    }

    /**
     * 是否应该把本地状态推进到新状态。
     *
     * <p>规则：
     * <ul>
     *   <li>新状态为空 → 不推进</li>
     *   <li>当前为空 → 直接采用</li>
     *   <li>已结算(5) 冻结 —— 账已做完，任何回调都不该改它</li>
     *   <li>作废(6) 只在未结算时允许</li>
     *   <li>已作废的单，正常状态不能拉活</li>
     *   <li>其余：新状态 &gt; 当前状态才推进（防乱序回退）</li>
     * </ul>
     */
    public static boolean shouldAdvance(Integer currentStatus, Integer newStatus) {
        if (newStatus == null) {
            return false;
        }
        if (currentStatus == null) {
            return true;
        }
        if (currentStatus == LOCAL_SETTLED) {
            return false;
        }
        if (newStatus == LOCAL_CANCELLED) {
            return true;
        }
        if (currentStatus == LOCAL_CANCELLED) {
            return false;
        }
        return newStatus > currentStatus;
    }
}
