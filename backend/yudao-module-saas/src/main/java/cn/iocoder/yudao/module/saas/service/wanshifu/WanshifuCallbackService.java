/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.wanshifu;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDispatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.wanshifu.WanshifuCallbackLogDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectDispatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.wanshifu.WanshifuCallbackLogMapper;
import cn.iocoder.yudao.module.saas.framework.wanshifu.core.WanshifuStatusMapper;
import cn.iocoder.yudao.module.saas.framework.wanshifu.core.bo.WanshifuCallbackResp;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 万师傅服务节点回调处理。
 *
 * <p>文档：<a href="https://www.apifox.cn/apidoc/project-949528/doc-802872">服务节点通知</a>
 *
 * <p><b>处理顺序：先落日志，再动业务</b>。
 * 回调是"推一次就不管"的模式，解析失败还丢原文的话，联调时完全没法排查。
 *
 * <p><b>字段对应关系（容易搞错的地方）</b>：
 * <ul>
 *   <li>回调里的 {@code thirdOrderId} 就是我们下单时传的 {@code orderId}，
 *       也就是<b>派工单号 dispatchNo</b>——不是万师傅自己的订单号</li>
 *   <li>万师傅自己的订单号在 {@code user_order_create} 节点的
 *       {@code data.wanshifuOrderNo} 里，只在那一个节点给一次</li>
 * </ul>
 *
 * <p><b>关于安全</b>：文档没有给回调签名机制（只有下单侧有 checkData）。
 * 所以防护靠：URL 不可猜 + 只接受已知 dispatchNo 的推送
 * （查不到派工单的直接跳过，不会凭空造数据）+ 原文全量留档可审计。
 */
@Slf4j
@Service
public class WanshifuCallbackService {

    @Resource
    private WanshifuCallbackLogMapper callbackLogMapper;
    @Resource
    private ProjectDispatchMapper projectDispatchMapper;

    /**
     * 处理服务节点回调。
     *
     * @param rawBody 原始报文
     * @return 万师傅要求的固定格式响应（永远是 200，原因见 {@link WanshifuCallbackResp}）
     */
    public WanshifuCallbackResp handleNode(String rawBody) {
        WanshifuCallbackLogDO logDO = newLog("node", rawBody);
        JsonNode json = safeParse(rawBody);
        if (json == null) {
            finish(logDO, "failed", "报文不是合法 JSON，已留存原文");
            return WanshifuCallbackResp.ok("原文已记录");
        }

        String orderStatus = text(json, "orderStatus");
        String thirdOrderId = text(json, "thirdOrderId");   // = 我们的 dispatchNo
        JsonNode data = json.get("data");

        logDO.setThirdOrderNo(thirdOrderId);
        if (orderStatus == null || orderStatus.isBlank()) {
            finish(logDO, "failed", "缺少 orderStatus 字段");
            return WanshifuCallbackResp.ok("缺少 orderStatus");
        }

        // ---------- 下单结果：唯一会带万师傅订单号的节点 ----------
        if ("user_order_create".equals(orderStatus)) {
            return handleOrderCreate(logDO, thirdOrderId, data, orderStatus);
        }

        // ---------- 其余节点：改状态 ----------
        return applyStatus(logDO, orderStatus, thirdOrderId, data);
    }

    /**
     * 下单结果通知：成功记万师傅订单号，失败记原因。
     *
     * <p>这个节点的 {@code data.isCreateOrderSuccess} 才是"下单到底成不成"的答案。
     * 下单接口返回的"接收成功"不算数。
     */
    private WanshifuCallbackResp handleOrderCreate(WanshifuCallbackLogDO logDO, String dispatchNo,
                                                    JsonNode data, String orderStatus) {
        ProjectDispatchDO dispatch = findByDispatchNo(dispatchNo);
        if (dispatch == null) {
            finish(logDO, "skipped", "找不到对应派工单：" + dispatchNo);
            return WanshifuCallbackResp.ok("找不到派工单");
        }
        boolean success = data != null && data.has("isCreateOrderSuccess")
                && data.get("isCreateOrderSuccess").asBoolean();
        String msg = data == null ? null : text(data, "msg");

        ProjectDispatchDO update = new ProjectDispatchDO();
        update.setId(dispatch.getId());
        update.setThirdStatus(orderStatus);
        update.setThirdSyncTime(LocalDateTime.now());
        if (success) {
            // 万师傅订单号只在这个节点给一次，必须存下来（后续对账/关单都要用）
            String wsOrderNo = data == null ? null : text(data, "wanshifuOrderNo");
            update.setThirdOrderNo(wsOrderNo);
            update.setThirdErrorMsg(null);
            projectDispatchMapper.updateById(update);
            finish(logDO, "success", null);
            log.info("[wanshifu-callback] 派工单 {} 下单成功，万师傅单号={}", dispatchNo, wsOrderNo);
        } else {
            update.setThirdErrorMsg(msg == null ? "万师傅下单失败" : msg);
            projectDispatchMapper.updateById(update);
            finish(logDO, "success", "下单失败已记录：" + msg);
            log.warn("[wanshifu-callback] 派工单 {} 下单失败：{}", dispatchNo, msg);
        }
        return WanshifuCallbackResp.ok();
    }

    /**
     * 按节点推进派工单状态。
     *
     * <p>不满足推进条件时（幂等、乱序回退、未知节点）**照常返回 200**——
     * 文档明确要求：业务上不允许操作也返回 200，否则对方会做无效重试。
     */
    private WanshifuCallbackResp applyStatus(WanshifuCallbackLogDO logDO, String orderStatus,
                                             String dispatchNo, JsonNode data) {
        // 原始节点串每次都存，方便事后核对（哪怕不改状态）
        Integer localStatus = WanshifuStatusMapper.toLocalStatus(orderStatus);
        ProjectDispatchDO dispatch = findByDispatchNo(dispatchNo);
        if (dispatch == null) {
            finish(logDO, "skipped", "找不到对应派工单：" + dispatchNo);
            return WanshifuCallbackResp.ok("找不到派工单");
        }

        // 同步原始状态 + 师傅信息（不管推不推进状态，这些都要更新）
        ProjectDispatchDO update = new ProjectDispatchDO();
        update.setId(dispatch.getId());
        update.setThirdStatus(orderStatus);
        update.setThirdSyncTime(LocalDateTime.now());
        if (data != null) {
            String masterName = text(data, "masterName");
            String masterPhone = text(data, "masterPhone");
            if (masterName != null) {
                update.setThirdMasterName(masterName);
            }
            if (masterPhone != null) {
                update.setThirdMasterPhone(masterPhone);
            }
            // 报价节点的 offerPrice 是金额，可以当费用参考
            if (data.has("offerPrice") && !data.get("offerPrice").isNull()) {
                try {
                    update.setThirdFee(new java.math.BigDecimal(data.get("offerPrice").asString()));
                } catch (Exception ignored) {
                    // 金额格式异常不该阻断状态回写
                }
            }
        }

        if (localStatus == null) {
            // 不改状态的节点（退款/投诉/加急/挂起/子费用）与未知节点
            String reason = WanshifuStatusMapper.NON_STATE_NODES.contains(orderStatus)
                    ? "该节点不改状态（只留档）"
                    : "未知节点，未映射";
            projectDispatchMapper.updateById(update);
            finish(logDO, "skipped", reason);
            return WanshifuCallbackResp.ok(reason);
        }

        if (!WanshifuStatusMapper.shouldAdvance(dispatch.getStatus(), localStatus)) {
            // 幂等 / 乱序回退 / 已结算冻结：不改本地状态，但原始节点已记录
            projectDispatchMapper.updateById(update);
            String reason = "状态不推进（当前=" + dispatch.getStatus() + "，目标=" + localStatus + "）";
            finish(logDO, "skipped", reason);
            return WanshifuCallbackResp.ok(reason);
        }

        update.setStatus(localStatus);
        projectDispatchMapper.updateById(update);
        finish(logDO, "success", null);
        log.info("[wanshifu-callback] 派工单 {} 状态推进 {} → {}（节点 {}）",
                dispatchNo, dispatch.getStatus(), localStatus, orderStatus);
        return WanshifuCallbackResp.ok();
    }

    // ==================== 内部 ====================

    private ProjectDispatchDO findByDispatchNo(String dispatchNo) {
        if (dispatchNo == null || dispatchNo.isBlank()) {
            return null;
        }
        // 不用 selectOne：MyBatis-Plus + PostgreSQL 下会报 "statement closed"
        List<ProjectDispatchDO> list = projectDispatchMapper.selectList(
                new LambdaQueryWrapper<ProjectDispatchDO>()
                        .eq(ProjectDispatchDO::getDispatchNo, dispatchNo)
                        .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private WanshifuCallbackLogDO newLog(String type, String rawBody) {
        WanshifuCallbackLogDO logDO = new WanshifuCallbackLogDO();
        logDO.setTenantId(0L);           // 平台级日志
        logDO.setCallbackType(type);
        logDO.setRawBody(truncate(rawBody, 60000));
        logDO.setProcessResult("failed"); // 先按失败写，成功再改
        return logDO;
    }

    /** 落库并回填结果 */
    private void finish(WanshifuCallbackLogDO logDO, String result, String errorMsg) {
        logDO.setProcessResult(result);
        logDO.setErrorMsg(truncate(errorMsg, 500));
        try {
            callbackLogMapper.insert(logDO);
        } catch (Exception e) {
            // 落库失败也不能抛——抛出去会变成非 200，触发对方无限重推
            log.error("[wanshifu-callback] 日志落库失败，报文：{}", truncate(logDO.getRawBody(), 300), e);
        }
    }

    private static JsonNode safeParse(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.parseObject(rawBody, JsonNode.class);
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.has(field)) {
            return null;
        }
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asString();
        return s == null || s.isBlank() ? null : s;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max) + "...[truncated]";
    }
}
