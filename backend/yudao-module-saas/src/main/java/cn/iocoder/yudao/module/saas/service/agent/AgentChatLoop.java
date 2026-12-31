/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPreviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.agent.gateway.handler.PlanArgs;
import cn.iocoder.yudao.module.saas.service.customer.CustomerService;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对话主循环 —— 模型要工具就给工具，要到出答案为止
 *
 * <b>为什么单独一个类</b>
 *   「组上下文 + 拼提示词」和「工具往返」是两件事，混在一起既超长又难测。
 *   这里只管循环：发请求 → 有 tool_calls 就执行并回灌 → 没 tool_calls 就是最终答案。
 *
 * <b>两条硬边界</b>
 *   ① 最多 {@link AgentChatToolService#MAX_TOOL_ROUNDS} 轮。模型有时会反复查同一个东西，
 *      不设上限能把一次提问烧成几十次调用。
 *   ② 需要确认的写操作**不在循环里执行**，只记进 pending 返回给前端。
 *      模型看到的是「已提交，等待用户确认」，它就不会以为已经做完了。
 */
@Slf4j
@Component
public class AgentChatLoop {

    @Resource
    private AgentLlmClient llmClient;
    @Resource
    private AgentChatToolService toolService;
    /** 确认卡上的「实收金额」靠它试算，不靠模型自报 */
    @Resource
    private PlanService planService;
    @Resource
    private CustomerService customerService;

    /**
     * 单笔金额确认阈值（元），与网关侧同一份配置。
     *
     * <p>站内助手本来对 finance.voucher 一律确认（need_confirm 默认 true），
     * 但管理员可以在 agent_tool 里把它改成 false。改完以后大额凭证就会被模型
     * 一句话直接记进账里 —— 阈值这条闸必须独立于 need_confirm 开关存在。
     */
    @Value("${saas.agent.finance.confirm-amount-threshold:10000}")
    private BigDecimal confirmAmountThreshold = new BigDecimal("10000");

    /** 循环结果：最终答案 + 过程中调了哪些工具 + 哪些动作在等用户确认 */
    public record LoopResult(String answer, List<Map<String, Object>> steps,
                             List<Map<String, Object>> pending, String rawWhenEmpty) {
    }

    /**
     * 跑完一轮完整对话（可能包含多次工具往返）
     *
     * @param config    模型配置
     * @param messages  已组好的消息列表（含 system + 历史 + 本轮提问），本方法会就地追加
     * @param tools     OpenAI tools 数组；空表示这次不给工具
     */
    public LoopResult run(AgentLlmConfigDO config, List<Map<String, Object>> messages,
                          List<Map<String, Object>> tools) {
        List<Map<String, Object>> steps = new ArrayList<>();
        List<Map<String, Object>> pending = new ArrayList<>();
        /*
         * 同一份查询只执行一次。
         *
         * 实测踩过：MiniMax M3 拿到 21 条客户数据后，觉得「还不够」又用同样的参数连查 4 次，
         * 界面上就是「查询客户」重复挂 4 个标签，token 也白烧。
         * 第二次之后不再打数据库，直接把上次结果再给它一遍，并明确说「刚查过」。
         */
        Map<String, String> executed = new LinkedHashMap<>();
        Map<String, Integer> callCount = new LinkedHashMap<>();
        String rawForDebug = null;

        for (int round = 0; round < AgentChatToolService.MAX_TOOL_ROUNDS; round++) {
            Map<String, Object> payload = payloadOf(config, messages, tools);
            String raw = llmClient.chatWithThinkingFallback(config, payload);
            rawForDebug = raw;

            List<Map<String, Object>> calls = llmClient.extractToolCalls(raw);
            if (calls.isEmpty()) {
                // 没有工具调用 = 模型给最终答案了
                return new LoopResult(llmClient.extractContent(raw), steps, pending, raw);
            }

            /*
             * 关键：先把 assistant 这条「带 tool_calls 的消息」原样塞回历史。
             * OpenAI 协议要求 tool 消息必须紧跟在对应的 assistant tool_calls 之后，
             * 少这一条后端会直接 400（缺 tool_call_id 的父消息）。
             */
            messages.add(assistantToolCallMessage(calls));

            for (Map<String, Object> call : calls) {
                handleOneCall(call, messages, steps, pending, executed, callCount);
            }
        }

        /*
         * 轮数耗尽还没答案。不再硬问，直接把「已经做了什么」告诉用户 ——
         * 比返回一个空白或者继续烧 token 都实在。
         */
        String summary = steps.isEmpty()
                ? "这个问题需要多步查询，超过了单次上限，请把问题拆小一点再问。"
                : "已经完成的查询：" + joinLabels(steps) + "。还没形成最终结论，请把问题说得更具体一些。";
        return new LoopResult(summary, steps, pending, rawForDebug);
    }

    /** 处理单个 tool_call：能执行的执行，要确认的挂起 */
    private void handleOneCall(Map<String, Object> call, List<Map<String, Object>> messages,
                               List<Map<String, Object>> steps, List<Map<String, Object>> pending,
                               Map<String, String> executed, Map<String, Integer> callCount) {
        String callId = str(call.get("id"));
        Map<String, Object> function = asMap(call.get("function"));
        String toolName = str(function.get("name"));
        Map<String, Object> args = parseArgs(function.get("arguments"));
        String label = toolService.labelOf(toolName);
        String content;

        String signature = toolName + "|" + args.toString();
        String previous = executed.get(signature);
        int times = callCount.getOrDefault(toolName, 0);

        if (!toolService.supports(toolName)) {
            content = "工具不可用：" + toolName + "。请换一种方式回答用户，或直接说明做不到。";
            steps.add(step(toolName, label, false, "不可用"));
        } else if (previous != null) {
            // 同样的工具 + 同样的参数，第二次不再打数据库
            content = "这次查询的参数和上一次完全相同，结果也相同，不要重复查。上次结果：" + previous;
            steps.add(step(toolName, label, true, "已查过"));
        } else if (times >= 2) {
            /*
             * 同一工具本次对话已经查过 2 次，第 3 次起直接拒绝。
             *
             * 实测踩过：MiniMax M3 拿到列表后反复微调 pageSize 再查，一连 5 次都不出结论，
             * 界面上一串「查询客户」，用户什么也没得到。按参数去重挡不住这种
             * ——参数每次都不一样。所以再加一道「按工具计数」的硬闸。
             */
            content = "「" + label + "」本次对话已查询过 " + times + " 次，不要再用不同参数重查。"
                    + "请直接用已经拿到的数据回答用户；如果数据确实不够，就告诉用户还缺什么。";
            steps.add(step(toolName, label, true, "已查过 " + times + " 次，不再重复"));
        } else if (toolService.needConfirm(toolName) || exceedsAmountThreshold(toolName, args)) {
            /*
             * 写操作挂起。注意要把参数原样带回前端 —— 用户确认时按同一份参数执行，
             * 而不是让模型再生成一次（再生成一次可能就不是同一个客户了）。
             */
            Map<String, Object> action = new LinkedHashMap<>();
            action.put("callId", callId);
            action.put("toolName", toolName);
            action.put("label", label);
            action.put("args", args);
            action.put("summary", describeAction(label, args));
            enrichFinanceRisk(action, toolName, args);
            enrichPlanRisk(action, toolName, args);
            pending.add(action);
            content = "已提交给用户确认，尚未执行。不要告诉用户已经完成，应说明「已准备执行，等待你点确认」。";
            steps.add(step(toolName, label, true, "等待确认"));
        } else {
            try {
                AgentToolResult result = toolService.execute(toolName, args);
                content = toolService.resultToContent(result);
                executed.put(signature, content);
                callCount.merge(toolName, 1, Integer::sum);
                steps.add(step(toolName, label, true, noteOf(toolName, result)));
            } catch (Exception e) {
                // 工具报错也要回灌给模型，让它能换路子或者如实告诉用户做不到
                log.warn("[handleOneCall][tool({}) 执行失败: {}]", toolName, e.getMessage());
                content = "工具执行失败：" + AgentLlmClient.brief(e.getMessage())
                        + "。请如实告诉用户这次没成功，不要编造结果。";
                steps.add(step(toolName, label, false, "失败"));
            }
        }

        messages.add(Map.of("role", "tool", "tool_call_id", callId, "content", content));
    }

    // ==================== 组装 ====================

    private Map<String, Object> payloadOf(AgentLlmConfigDO config, List<Map<String, Object>> messages,
                                          List<Map<String, Object>> tools) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", config.getModel());
        payload.put("messages", messages);
        payload.put("temperature", config.getTemperature() == null
                ? new BigDecimal("0.30") : config.getTemperature());
        payload.put("max_tokens", config.getMaxTokens() == null ? 1024 : config.getMaxTokens());
        payload.put("stream", false);
        if (tools != null && !tools.isEmpty()) {
            payload.put("tools", tools);
            // auto：查数据类问题模型自己决定要不要查；闲聊就不查，省一次往返
            payload.put("tool_choice", "auto");
        }
        return payload;
    }

    /** 把模型的 tool_calls 原样转成一条 assistant 消息 */
    private static Map<String, Object> assistantToolCallMessage(List<Map<String, Object>> calls) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "assistant");
        message.put("content", null);
        message.put("tool_calls", calls);
        return message;
    }

    private static Map<String, Object> step(String toolName, String label, boolean ok, String note) {
        Map<String, Object> one = new LinkedHashMap<>();
        one.put("tool", toolName);
        one.put("label", label);
        one.put("ok", ok);
        one.put("note", note);
        return one;
    }

    /**
     * 步骤备注：默认「完成」，kb.search 额外带上命中的文档名
     *
     * <p>为什么要多这一句：agent 会话落库的 refs 是从 steps 还原的（见 AgentChatServiceImpl#kbRefsOf），
     * 而工具返回的 data（含 doc 名）只回灌给模型、不进 steps。不在这里留文档名，
     * 历史回看就永远看不到「这个答案出自哪份资料」，而知识问答那条路径是看得到的。
     * 只留前 3 份：note 是给用户看的一行标签，不是正文。
     */
    private static String noteOf(String toolName, AgentToolResult result) {
        if (!"kb.search".equals(toolName) || !(result.getData() instanceof Map<?, ?> data)) {
            return "完成";
        }
        if (!(data.get("hits") instanceof List<?> hits) || hits.isEmpty()) {
            return "无命中";
        }
        List<String> docs = new ArrayList<>();
        for (Object one : hits) {
            if (!(one instanceof Map<?, ?> row)) {
                continue;
            }
            String doc = str(row.get("doc"));
            if (!doc.isBlank() && !docs.contains(doc)) {
                docs.add(doc);
            }
            if (docs.size() >= 3) {
                break;
            }
        }
        return "命中 " + hits.size() + " 条" + (docs.isEmpty() ? "" : "：" + String.join("、", docs));
    }

    /**
     * 给用户看的一句话摘要
     *
     * 不能只拼参数值 —— 实测出来是「登记收支：88 / 1 / 1」，用户根本不知道 1 是门店还是类型。
     * 按工具挑出真正要看的字段，并带上中文名。
     */
    private static String describeAction(String label, Map<String, Object> args) {
        if (args.isEmpty()) {
            return label;
        }
        List<String> parts = new ArrayList<>();
        for (String field : summaryFields(label, args)) {
            String v = str(args.get(field));
            if (v.isBlank()) {
                continue;
            }
            parts.add(fieldLabel(field) + " " + v);
        }
        if (parts.isEmpty()) {
            // 兜底：真挑不出来就按原样列前两个，至少能对上用户刚说的话
            int n = 0;
            for (Map.Entry<String, Object> e : args.entrySet()) {
                String v = str(e.getValue());
                if (!v.isBlank()) {
                    parts.add(fieldLabel(e.getKey()) + " " + v);
                    if (++n >= 2) {
                        break;
                    }
                }
            }
        }
        return label + (parts.isEmpty() ? "" : "：" + String.join("，", parts));
    }

    /**
     * 资金类动作超过阈值时，把「金额 / 门店 / 超阈值」提到确认卡顶层
     *
     * <p>为什么不能只靠 args：确认卡的渲染方拿的是 summary（一句话），args 不一定展开。
     * 用户点确认前必须看得到「多少钱、记哪个门店」—— 记错门店的账事后只能走反向凭证。
     */
    private void enrichFinanceRisk(Map<String, Object> action, String toolName, Map<String, Object> args) {
        if (toolName == null || !toolName.startsWith("finance.")) {
            return;
        }
        Object amount = args.get("amount");
        if (amount != null) {
            action.put("amount", amount);
        }
        Object deptId = args.get("deptId");
        if (deptId != null) {
            action.put("deptId", deptId);
        }
        if (exceedsAmountThreshold(toolName, args)) {
            action.put("exceedsConfirmThreshold", true);
            action.put("confirmThreshold", confirmAmountThreshold);
            action.put("summary", String.valueOf(action.get("summary"))
                    + "（金额已达 " + confirmAmountThreshold.toPlainString()
                    + " 元确认阈值，请再核对一次门店与收支类别）");
        }
    }

    /**
     * 方案类动作的确认卡补充：客户名 + 方案名 + 明细条数 + **实收总额**
     *
     * <p>为什么金额必须在这里算，而不是让模型在参数里自报：
     * 确认卡是用户核对金额的唯一一次机会。模型自报一个数（它算错过、也可能压根没算），
     * 用户按这个数点了确认，落库的却是后端重算的另一个数 —— 错单的责任在系统。
     * 所以这里直接跑一次 {@code PlanService.preview}（只算不落库，与保存同一套规则），
     * 把后端算出来的实收写到卡片上。
     *
     * <p>算价不通过（击穿最低零售价、产品停用）时不藏起来：
     * 把原因写进摘要，用户在点确认之前就该知道这单有问题。
     */
    private void enrichPlanRisk(Map<String, Object> action, String toolName, Map<String, Object> args) {
        if (!"plan.create".equals(toolName)) {
            return;
        }
        // 站内助手的调用方就是当前登录人，与 AgentChatToolService#execute 同一口径
        AgentCallContext ctx = new AgentCallContext(SecurityFrameworkUtils.getLoginUserId(),
                TenantContextHolder.getTenantId(), 20, "站内助手");
        PlanSaveReqVO reqVO;
        try {
            reqVO = PlanArgs.parse(args, ctx);
        } catch (Exception e) {
            // 参数本身不合法，交给执行器/模型去纠正，这里不编一个摘要出来
            return;
        }
        int itemCount = reqVO.getItems().size();
        String customerName = customerNameOf(reqVO.getCustomerId());
        StringBuilder summary = new StringBuilder("新建方案：客户 ").append(customerName)
                .append("，方案 ").append(reqVO.getName())
                .append("，明细 ").append(itemCount).append(" 条");
        try {
            PlanPreviewRespVO preview = planService.preview(reqVO);
            summary.append("，实收 ").append(preview.getFinalAmount().toPlainString()).append(" 元");
            if (Boolean.TRUE.equals(preview.getWarn()) && preview.getWarnMessage() != null) {
                summary.append("（").append(preview.getWarnMessage()).append("）");
            }
            action.put("finalAmount", preview.getFinalAmount());
        } catch (Exception e) {
            summary.append("；算价未通过：").append(AgentLlmClient.brief(e.getMessage()));
        }
        action.put("itemCount", itemCount);
        action.put("customerName", customerName);
        action.put("summary", summary.toString());
    }

    /** 客户名；查不到就退回编号，不要在确认卡上留空白 */
    private String customerNameOf(Long customerId) {
        try {
            CustomerDO customer = customerService.getCustomer(customerId);
            if (customer != null && customer.getName() != null) {
                return customer.getName();
            }
        } catch (Exception e) {
            log.warn("[customerNameOf][客户({}) 读取失败，确认卡退回编号] {}", customerId, e.getMessage());
        }
        return "编号 " + customerId;
    }

    /** 这次调用是不是「金额达到阈值」—— 与 need_confirm 无关，是一条独立的硬闸 */
    private boolean exceedsAmountThreshold(String toolName, Map<String, Object> args) {
        if (toolName == null || !toolName.startsWith("finance.") || confirmAmountThreshold == null) {
            return false;
        }
        Object raw = args.get("amount");
        if (raw == null) {
            return false;
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim()).compareTo(confirmAmountThreshold) >= 0;
        } catch (NumberFormatException e) {
            // 金额格式不对交给工具去报「参数不合法」，这里不越权造错误
            return false;
        }
    }

    /** 各工具最该让用户确认的字段（顺序即展示顺序） */
    private static List<String> summaryFields(String label, Map<String, Object> args) {
        if (label.contains("收支")) {
            List<String> f = new ArrayList<>();
            String bizType = str(args.get("bizType"));
            f.add("amount");
            // 1=收入 2=支出，直接换成中文，比让用户理解枚举值强
            if ("2".equals(bizType)) {
                f.add("expenseType");
            } else {
                f.add("incomeType");
            }
            f.add("deptId");
            return f;
        }
        if (label.contains("客户")) {
            return List.of("name", "phone");
        }
        if (label.contains("设备")) {
            return List.of("deviceId", "service");
        }
        if (label.contains("场景")) {
            return List.of("sceneId");
        }
        return List.of();
    }

    /** 参数名 → 中文，避免摘要里出现字段名英文 */
    private static String fieldLabel(String field) {
        return switch (field) {
            case "amount" -> "金额";
            case "deptId" -> "门店";
            case "incomeType" -> "收入类别";
            case "expenseType" -> "支出类别";
            case "name" -> "姓名";
            case "phone" -> "电话";
            case "deviceId" -> "设备";
            case "service" -> "动作";
            case "sceneId" -> "场景";
            default -> field;
        };
    }

    private static String joinLabels(List<Map<String, Object>> steps) {
        List<String> labels = new ArrayList<>();
        for (Map<String, Object> one : steps) {
            String label = str(one.get("label"));
            if (!label.isBlank()) {
                labels.add(label);
            }
        }
        return String.join("、", labels);
    }

    /** arguments 是模型给的一段 JSON 字符串，类型不对时当作空参数 */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseArgs(Object arguments) {
        if (arguments instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        String text = str(arguments);
        if (text.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> parsed = JsonUtils.parseObject(text, Map.class);
            return parsed == null ? new LinkedHashMap<>() : parsed;
        } catch (Exception e) {
            log.warn("[parseArgs] 参数解析失败，按空参数处理: {}", AgentLlmClient.brief(text));
            return new LinkedHashMap<>();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> map ? (Map<String, Object>) map : new LinkedHashMap<>();
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
