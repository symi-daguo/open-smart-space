/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 「方案能不能下单」的规则集合（只放判断，不碰数据库）
 *
 * 收在一个类里是因为有三个调用方：下单本身、预览、缺货预警。
 * 规则写三遍的那天，就是「预览说可以下单、点下去报状态不允许」的那天。
 */
public final class PlanConvertRules {

    /**
     * 可以下单的方案状态：1 草稿 / 2 待签单（= 已确认）
     *
     * 3 已签约及之后由合同/施工流程接管，不在本入口重复下单 —— 这是需求原文的边界。
     * 要放开到已签约，只改这一个常量。
     */
    public static final Set<Integer> CONVERTIBLE_STATUS = Set.of(1, 2);

    /** 占位前缀：真实单号是 XS…/XM…，不会以它开头，据此区分「正在下单」与「已下过单」 */
    public static final String PENDING_PREFIX = "PENDING-";

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            1, "草稿", 2, "待签单", 3, "已签约", 4, "施工中", 5, "已完工");

    private PlanConvertRules() {
    }

    public static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    /** 是否已经有单据：占位值不算「有」，否则一个失败事务的残留会让方案永久不可下单 */
    public static boolean hasOrder(Long orderId, String orderNo) {
        return orderId != null || (orderNo != null && !orderNo.isBlank() && !isPending(orderNo));
    }

    public static boolean isPending(String orderNo) {
        return orderNo != null && orderNo.startsWith(PENDING_PREFIX);
    }

    /** 占位值不外泄：展示成 null 比让前端看到 PENDING-a1b2c3 更像人话 */
    public static String visibleOrderNo(String orderNo) {
        return isPending(orderNo) ? null : orderNo;
    }

    /**
     * 不能下单的原因；返回 null 表示可以下单
     *
     * 只判「状态」与「有没有卡住的占位」，<b>不</b>把「已生成过销售单」算进来：
     * 销售单和项目出货单是两条独立的线（先卖货给客户、再给工地发货是常见顺序），
     * 已经出过销售单不代表不能再出出货单。已生成的单据由前端按单号分别禁用选项。
     */
    public static String blockReason(PlanDO plan) {
        Integer status = plan.getStatus();
        if (status == null || !CONVERTIBLE_STATUS.contains(status)) {
            return "方案状态为「" + statusLabel(status) + "」，只有草稿或待签单可以下单";
        }
        if (isPending(plan.getSaleOrderNo()) || isPending(plan.getProjectOutNo())) {
            return "上一次下单还没结束，请刷新后确认单据列表";
        }
        return null;
    }

    /** 幂等占位值：只要在事务里写入，任何失败都会跟着回滚，不会留下永久占位 */
    public static String newToken() {
        return PENDING_PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
