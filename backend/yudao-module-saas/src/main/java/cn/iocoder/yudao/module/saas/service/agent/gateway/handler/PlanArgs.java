/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID;

/**
 * 方案入参（{@link PlanSaveReqVO}）的组装，给三个地方共用：
 * {@code plan.preview} / {@code plan.create} 两个执行器，以及对话循环里「确认卡要显示实收金额」的那次试算。
 *
 * <p><b>为什么要抽出来而不是各写一遍</b>
 * 手写两遍必然漂移：确认卡上算出 8000、真正落库时算出 8300，
 * 用户按 8000 点了确认，错的是系统而不是他。
 * 唯一的组装入口才能保证「确认时看到的金额」与「保存下来的金额」是同一套参数算出来的。
 *
 * <p><b>为什么同时接受数组和 JSON 字符串</b>
 * 模型给嵌套数组有两种常见形态：直接给 {@code List<Map>}，或者把整段数组塞成一个字符串
 * （{@code "[{\"productId\":1}]"}）。两种都收，避免因为一个引号让整条链断在参数解析上。
 */
public final class PlanArgs {

    private PlanArgs() {
    }

    /** 组装方案入参。customerId / name / items 缺失或非法时抛 AGENT_GATEWAY_PARAM_INVALID */
    public static PlanSaveReqVO parse(Map<String, Object> params, AgentCallContext ctx) {
        PlanSaveReqVO reqVO = new PlanSaveReqVO();
        reqVO.setDeptId(ctx.optLong(params, "deptId"));
        reqVO.setCustomerId(ctx.requireLong(params, "customerId"));
        reqVO.setName(ctx.requireString(params, "name"));
        reqVO.setProjectName(ctx.optString(params, "projectName"));
        reqVO.setDescription(ctx.optString(params, "description"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setDiscount(ctx.optDecimal(params, "discount"));
        reqVO.setIsTemplate(ctx.optBool(params, "isTemplate"));
        reqVO.setRooms(parseRooms(params.get("rooms"), ctx));
        reqVO.setItems(parseItems(params.get("items"), ctx));
        return reqVO;
    }

    private static List<PlanSaveReqVO.Room> parseRooms(Object raw, AgentCallContext ctx) {
        List<Map<String, Object>> rows = asRows(raw, "rooms");
        if (rows.isEmpty()) {
            return List.of();
        }
        List<PlanSaveReqVO.Room> rooms = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            PlanSaveReqVO.Room room = new PlanSaveReqVO.Room();
            room.setName(ctx.optString(row, "name"));
            room.setSort(ctx.optInt(row, "sort"));
            rooms.add(room);
        }
        return rooms;
    }

    private static List<PlanSaveReqVO.Item> parseItems(Object raw, AgentCallContext ctx) {
        List<Map<String, Object>> rows = asRows(raw, "items");
        if (rows.isEmpty()) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, "items",
                    "至少需要一项产品明细；没有明细就报不出价，请先用 product.query 选产品");
        }
        List<PlanSaveReqVO.Item> items = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            PlanSaveReqVO.Item item = new PlanSaveReqVO.Item();
            item.setProductId(ctx.requireLong(row, "productId"));
            Integer quantity = ctx.optInt(row, "quantity");
            // 数量不是必填（不填按 1），但 0 和负数必须报错 —— 静默兜底成 1 会让人以为改成功了
            if (quantity != null && quantity < 1) {
                throw exception(AGENT_GATEWAY_PARAM_INVALID, "quantity",
                        "数量至少为 1，实际是「" + quantity + "」");
            }
            item.setQuantity(quantity);
            item.setIsGift(ctx.optBool(row, "isGift"));
            item.setRemark(ctx.optString(row, "remark"));
            item.setRoomIndex(ctx.optInt(row, "roomIndex"));
            items.add(item);
        }
        return items;
    }

    /** 把「List<Map> / JSON 数组字符串 / 单个对象」统一成 List<Map> */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asRows(Object raw, String paramName) {
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof String text) {
            if (text.isBlank()) {
                return List.of();
            }
            try {
                List<Map> parsed = JsonUtils.parseArray(text.trim(), Map.class);
                return parsed == null ? List.of() : (List<Map<String, Object>>) (List<?>) parsed;
            } catch (Exception e) {
                throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName,
                        "应为数组，实际是无法解析的字符串「" + text + "」");
            }
        }
        if (raw instanceof List<?> list) {
            List<Map<String, Object>> rows = new ArrayList<>(list.size());
            for (Object one : list) {
                if (one instanceof Map<?, ?> map) {
                    rows.add((Map<String, Object>) map);
                } else if (one instanceof String text) {
                    // 有的模型会把每一项再序列化成字符串，这里顺手接住
                    Map<String, Object> parsed = JsonUtils.parseObject(text, Map.class);
                    if (parsed != null) {
                        rows.add(parsed);
                    }
                } else {
                    throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName,
                            "每一项都必须是对象，实际是「" + one + "」");
                }
            }
            return rows;
        }
        throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName, "应为数组");
    }
}
