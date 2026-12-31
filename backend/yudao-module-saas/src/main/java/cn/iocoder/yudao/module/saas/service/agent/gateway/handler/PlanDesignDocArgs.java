/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentDocReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID;

/**
 * 方案设计文档（{@link PlanAgentDocReqVO}）的参数组装，给
 * {@code plan.design.validate} / {@code plan.design.apply} 共用。
 *
 * <p><b>为什么两种形态都收</b>
 * 模型给嵌套结构有三种常见写法：
 * <ol>
 *   <li>正常的 {@code Map} / {@code List<Map>}</li>
 *   <li>把整段数组塞成字符串：{@code "rooms": "[{\"key\":\"living\"}]"}</li>
 *   <li>把单个对象也塞成字符串：{@code "plan": "{\"name\":\"...\"}"}</li>
 * </ol>
 * 只认第一种的话，整条交付链会断在一个引号上，而且报错信息是「结构不合法」，
 * 调用方根本不知道要改哪里。这里统一归一化后再交给 Jackson 转 VO，
 * 与 {@link PlanArgs#parse} 的口径保持一致（那个类只服务 plan.create / plan.preview 的扁平结构，
 * 是本模块既有的「双形态解析」做法）。
 *
 * <p>参数缺失不在这里抛：必填性由 {@code PlanAgentService#validate} 负责
 * （要给出带 JSON 路径的 issue）。这里只负责「结构能不能解析」。
 */
public final class PlanDesignDocArgs {

    private PlanDesignDocArgs() {
    }

    /**
     * 把网关的 {@code params} 转成设计文档
     *
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException
     *         结构无法解析时抛 {@code AGENT_GATEWAY_PARAM_INVALID}
     */
    public static PlanAgentDocReqVO parse(Map<String, Object> params) {
        Map<String, Object> source = params == null ? Map.of() : params;
        Map<String, Object> normalized = new LinkedHashMap<>(source);
        normalized.put("plan", asObject(source.get("plan"), "plan"));
        normalized.put("floorplan", asObject(source.get("floorplan"), "floorplan"));
        normalized.put("rooms", normalizeRooms(source.get("rooms")));
        normalized.put("walls", asRows(source.get("walls"), "walls"));
        normalized.put("items", asRows(source.get("items"), "items"));
        try {
            return JsonUtils.convertObject(normalized, PlanAgentDocReqVO.class);
        } catch (RuntimeException e) {
            // 不把原始异常完整抛给调用方：里面常带整段请求体
            throw exception(AGENT_GATEWAY_PARAM_INVALID, "design",
                    "设计文档结构不合法（字段类型对不上）：" + e.getMessage());
        }
    }

    /**
     * 把租户固定成「该 Agent Key 所属租户」
     *
     * <p>网关在 {@code bindCaller} 里已经设过一次（AgentGatewayService:193），这里再断言一次：
     * ① 让数据边界在工具这一层也写在脸上，读代码的人不用翻网关；
     * ② 单测/内部直调（不经网关）时不会落到「没有租户」的分支上。
     * 网关 finally 会还原成调用前的租户，所以这里改的是本次调用自己的作用域。
     */
    public static void bindTenant(AgentCallContext ctx) {
        if (ctx != null && ctx.getTenantId() != null) {
            TenantContextHolder.setTenantId(ctx.getTenantId());
        }
    }

    /**
     * 把 Service 的返回 VO 转成网关约定的 {@code Map} 数据体
     *
     * <p><b>为什么不手写字段</b>
     * 手写 {@code data.put("planId", ...)} 就是把 REST 的字段名抄第二遍，
     * 加字段时漏一处，机器人拿到的 JSON 就和后台页面不一致了。
     * 这里直接由同一份 VO 转换：字段名/嵌套结构天然一致，零漂移。
     *
     * <p>用 {@link LinkedHashMap} 而不是 HashMap：字段顺序与 VO 声明一致，
     * 便于人读审计回放与抓包对比（JSON 本身不要求顺序，但顺序稳定能少一次「这两个响应是不是同一个」的怀疑）。
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> asData(Object vo) {
        if (vo == null) {
            return null;
        }
        if (vo instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return JsonUtils.convertObject(vo, LinkedHashMap.class);
    }

    // ==================== 形态归一化 ====================

    /** 单对象：Map 直接用；JSON 字符串解析成 Map；其它形态报参数错 */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object raw, String paramName) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        if (raw instanceof String text) {
            if (text.isBlank()) {
                return null;
            }
            try {
                Map<String, Object> parsed = JsonUtils.parseObject(text.trim(), Map.class);
                return parsed == null ? null : parsed;
            } catch (RuntimeException e) {
                throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName,
                        "应为对象，实际是无法解析的字符串");
            }
        }
        throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName, "应为对象");
    }

    /** 房间数组：额外把每个房间的 polygon 字符串解析成顶点数组 */
    private static List<Map<String, Object>> normalizeRooms(Object raw) {
        List<Map<String, Object>> rows = asRows(raw, "rooms");
        if (rows.isEmpty()) {
            return rows;
        }
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            Object polygon = copy.get("polygon");
            if (polygon instanceof String text && !text.isBlank()) {
                try {
                    copy.put("polygon", JsonUtils.parseArray(text.trim(), Map.class));
                } catch (RuntimeException e) {
                    throw exception(AGENT_GATEWAY_PARAM_INVALID, "rooms[].polygon",
                            "应为顶点数组，实际是无法解析的字符串");
                }
            }
            result.add(copy);
        }
        return result;
    }

    /** 数组：List<Map> / JSON 数组字符串 / 每一项是 JSON 字符串的数组，都接住 */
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
            } catch (RuntimeException e) {
                throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName,
                        "应为数组，实际是无法解析的字符串");
            }
        }
        if (raw instanceof List<?> list) {
            List<Map<String, Object>> rows = new ArrayList<>(list.size());
            for (Object one : list) {
                if (one instanceof Map<?, ?> map) {
                    rows.add((Map<String, Object>) map);
                } else if (one instanceof String text) {
                    Map<String, Object> parsed = JsonUtils.parseObject(text, Map.class);
                    if (parsed != null) {
                        rows.add(parsed);
                    }
                } else {
                    throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName,
                            "每一项都必须是对象");
                }
            }
            return rows;
        }
        throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName, "应为数组");
    }
}
