/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 站内助手的工具能力 —— 把「模型想做什么」翻译成「调用哪个执行器」
 *
 * <b>与 AgentGatewayService 的分工</b>
 *   网关面向**外部机器人**：拿 API Key 换身份，逐个校验 key 策略、IP 白名单、限流、审计。
 *   这里面向**站内登录用户**：身份已经在 SecurityContext 里，工具的授权边界是
 *   「这个用户自己能看到的数据 + 模型配置里允许的板块」。
 *   两者共用同一批 {@link AgentToolHandler} 执行器 —— 只有一套业务实现，不重复写。
 *
 * <b>写操作不一上来就执行</b>
 *   {@code need_confirm=true} 的工具（控制设备、下发场景、登记收支）会先返回给前端
 *   「准备做什么」，由用户点确认再真正执行。理由是这些动作不可逆：
 *   模型理解错一句话就能把客户的灯全关掉、或者凭空多一条资金流水。
 *   查询类工具不需要确认 —— 只读，确认反而烦人。
 */
@Slf4j
@Service
public class AgentChatToolService {

    /** 站内助手一次最多处理多少条（没有 API Key 的 policy 可依，取一个够用且安全的值） */
    private static final int DEFAULT_MAX_BATCH = 20;

    /**
     * 单轮对话最多执行几次工具，防止模型来回打转把 token 烧光。
     *
     * <p>从 4 提到 6：实测「执行回家场景」要先查场景拿 sceneId、再查实例拿 instanceId，
     * 中间还会顺手查项目/设备确认打到哪台，四轮刚够查询、轮不到下发，
     * 表现就是「只查不下发，最后说还没形成结论」。6 轮能覆盖「查两样 + 下发 + 补救一次」。
     */
    public static final int MAX_TOOL_ROUNDS = 6;

    /**
     * 单次工具结果最多回灌多少字符。
     *
     * <p>8000 字符：约 40~50 行 JSON，覆盖绝大多数列表查询。
     * 原来 3000 只够 15 行左右，模型会把半截数据当全集去算分布 ——
     * 实测编出了和库里完全不符的客户状态占比。
     */
    private static final int MAX_TOOL_RESULT_CHARS = 8000;

    private final Map<String, AgentToolHandler> handlerMap = new HashMap<>();

    /**
     * 工具 → 执行所需的权限点。
     *
     * <p>以前站内助手只校验入口的 {@code saas:stats:query}，等于「能看经营看板」的人
     * 就能让模型调设备、记账。这里按工具所属业务域映射到后台同名的权限点：
     * 能做什么，就以「这个人在后台能不能做」为准，不在助手侧另造一套规则。
     * 目录里的工具必须在这里有映射，未映射的工具一律拒绝（fail closed）。
     */
    private static final Map<String, String> TOOL_PERMISSIONS = Map.ofEntries(
            Map.entry("device.control", "saas:iot:device:control"),
            Map.entry("device.query", "saas:iot:device:query"),
            Map.entry("scene.dispatch", "saas:iot:scene:dispatch"),
            Map.entry("scene.query", "saas:iot:scene:query"),
            Map.entry("iot.instance.query", "saas:iot:instance:query"),
            Map.entry("finance.voucher", "saas:finance:voucher:create"),
            Map.entry("project.query", "saas:project:query"),
            Map.entry("customer.query", "saas:customer:query"),
            Map.entry("customer.create", "saas:customer:create"),
            Map.entry("customer.update", "saas:customer:update"),
            Map.entry("customer.reception.query", "saas:customer:query"),
            Map.entry("customer.reception.create", "saas:customer:create"),
            Map.entry("customer.reception.update", "saas:customer:update"),
            Map.entry("customer.requirement.save", "saas:customer:update"),
            Map.entry("customer.requirement.planDraft", "saas:customer:update"),
            Map.entry("customer.journey.query", "saas:customer:query"),
            Map.entry("customer.context.query", "saas:customer:query"),
            Map.entry("customer.qa.archive", "saas:customer:update"),
            Map.entry("customer.qa.list", "saas:customer:query"),
            Map.entry("stock.query", "saas:stock:balance:query"),
            Map.entry("kb.search", "saas:kb:chat:query"),
            Map.entry("game.query", "saas:mkt:game:query"),
            Map.entry("game.draw.list", "saas:mkt:game:query"),
            Map.entry("game.activity.create", "saas:mkt:game:manage"),
            Map.entry("verify.stat", "saas:mkt:verify:query"),
            Map.entry("verify.code.consume", "saas:mkt:verify:manage"),
            Map.entry("scoring.result.query", "saas:scoring:query"),
            Map.entry("product.create", "saas:product:create"),
            Map.entry("project.create", "saas:project:create"),
            Map.entry("project.delivery.save", "saas:project:acceptance:create"),
            Map.entry("customer.campaign.create", "saas:customer:campaign:update"),
            Map.entry("aftersale.ticket.create", "saas:aftersale:create"),
            Map.entry("product.query", "saas:product:query"),
            Map.entry("product.model.list", "saas:product:query"),
            Map.entry("product.model.ingest", "saas:product:update"),
            Map.entry("plan.floorplan.style", "saas:plan:update"),
            Map.entry("plan.floorplan.query", "saas:plan:query"),
            Map.entry("plan.preview", "saas:plan:query"),
            Map.entry("plan.create", "saas:plan:update"),
            Map.entry("plan.cost.query", "saas:plan:query"),
            Map.entry("plan.design.schema", "saas:plan:query"),
            Map.entry("plan.design.validate", "saas:plan:query"),
            Map.entry("plan.design.apply", "saas:plan:update"),
            Map.entry("plan.design.inspect", "saas:plan:query"),
            Map.entry("plan.design.verify", "saas:plan:query"),
            Map.entry("plan.design.share", "saas:plan:update"),
            Map.entry("plan.share.receipt.list", "saas:plan:query"),
            Map.entry("plan.share.receipt.stats", "saas:plan:query"),
            Map.entry("contract.query", "saas:contract:query"),
            Map.entry("purchase.order.query", "saas:purchase-order:query"),
            Map.entry("aftersale.ticket.query", "saas:aftersale:query"),
            Map.entry("stats.overview.query", "saas:stats:query"),
            Map.entry("edu.course.query", "saas:edu-course:query"),
            // ===== 1.0.14 3D 空间包（MCP 复用 device / scene 既有权限码，spec §7） =====
            Map.entry("package.list", "saas:iot:device:query"),
            Map.entry("package.get", "saas:iot:device:query"),
            Map.entry("binding.propose", "saas:iot:device:query"),
            Map.entry("binding.set", "saas:iot:device:control"),
            Map.entry("object.transform", "saas:iot:device:control"),
            Map.entry("scene.bind", "saas:iot:scene:dispatch"),
            Map.entry("scene.activate", "saas:iot:scene:dispatch"),
            Map.entry("workspace.guide", "saas:stats:query"));

    /**
     * 需要同时具备多个权限点的工具：TOOL_PERMISSIONS 里的主权限 + 这里列出的附加权限。
     * 例如需求确认单转方案草稿同时涉及客户更新与方案创建，缺任一权限都不能执行。
     */
    private static final Map<String, List<String>> TOOL_ADDITIONAL_PERMISSIONS = Map.of(
            "customer.requirement.planDraft", List.of("saas:plan:create"));

    @Resource
    private AgentKeyService agentKeyService;

    @Resource
    private SecurityFrameworkService securityFrameworkService;

    public AgentChatToolService(List<AgentToolHandler> handlers) {
        for (AgentToolHandler handler : handlers) {
            handlerMap.put(handler.toolName(), handler);
        }
    }

    /**
     * 生成 OpenAI {@code tools} 数组
     *
     * @param allowedTools 模型配置里限定的板块；空表示「最小集」，不是全开
     * @return 按白名单 + 权限过滤后的工具定义
     */
    public List<Map<String, Object>> buildTools(List<String> allowedTools) {
        Set<String> effective = effectiveAllowedTools(allowedTools);
        List<Map<String, Object>> tools = new ArrayList<>();
        for (AgentToolCatalogRespVO catalog : agentKeyService.getToolCatalog()) {
            String name = catalog.getToolName();
            // 板块被关闭时，工具跟着下架：菜单藏了、接口 404 了，模型还能调就说不通
            if (Boolean.FALSE.equals(catalog.getModuleEnabled())) {
                continue;
            }
            // 执行器不存在就不告诉模型 —— 否则模型调了必然失败，白烧一轮 token
            if (!handlerMap.containsKey(name)) {
                continue;
            }
            if (!effective.contains(name)) {
                continue;
            }
            // 没有权限的工具不暴露给模型，避免模型反复尝试注定被拒的调用
            if (!hasToolPermission(name)) {
                continue;
            }
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", name);
            function.put("description", describe(catalog));
            function.put("parameters", AgentChatToolSchema.parameters(name));

            Map<String, Object> one = new LinkedHashMap<>();
            one.put("type", "function");
            one.put("function", function);
            tools.add(one);
        }
        return tools;
    }

    /**
     * 计算本次真正可用的工具集合。
     *
     * <p>allowedTools 为空时以前是「全部开放」，一个空配置就能让模型拿到设备控制、
     * 记账等写工具。现在改为最小集：只放只读、低风险、无需确认的工具。
     * 需要写能力时管理员必须显式授权具体工具名。
     */
    private Set<String> effectiveAllowedTools(List<String> allowedTools) {
        Set<String> effective = new LinkedHashSet<>();
        boolean minimalSet = allowedTools == null || allowedTools.isEmpty();
        for (AgentToolCatalogRespVO catalog : agentKeyService.getToolCatalog()) {
            String name = catalog.getToolName();
            if (minimalSet) {
                if (!isReadOnlyLowRisk(catalog)) {
                    continue;
                }
            } else if (!allowedTools.contains(name)) {
                continue;
            }
            effective.add(name);
        }
        return effective;
    }

    private boolean isReadOnlyLowRisk(AgentToolCatalogRespVO catalog) {
        return "low".equalsIgnoreCase(catalog.getRiskLevel())
                && !Boolean.TRUE.equals(catalog.getNeedConfirm());
    }

    /**
     * 工具要求的权限点。
     *
     * @return 权限点；目录外/未映射的工具返回 null，调用方必须拒绝
     */
    public String requiredPermission(String toolName) {
        return TOOL_PERMISSIONS.get(toolName);
    }

    /**
     * 当前登录用户是否有权执行该工具。
     *
     * <p>securityFrameworkService 为空只会出现在不装配 Security 的单测里，
     * 生产由 Spring 注入；此时放行是为了让工具编目类单测可跑，不影响线上校验。
     */
    private boolean hasToolPermission(String toolName) {
        String permission = requiredPermission(toolName);
        if (permission == null) {
            return false;
        }
        if (securityFrameworkService == null) {
            return true;
        }
        if (!securityFrameworkService.hasPermission(permission)) {
            return false;
        }
        List<String> additional = TOOL_ADDITIONAL_PERMISSIONS.get(toolName);
        if (additional != null) {
            for (String extra : additional) {
                if (!securityFrameworkService.hasPermission(extra)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 这个工具要不要人工确认才执行 */
    public boolean needConfirm(String toolName) {
        for (AgentToolCatalogRespVO catalog : agentKeyService.getToolCatalog()) {
            if (catalog.getToolName().equals(toolName)) {
                return Boolean.TRUE.equals(catalog.getNeedConfirm());
            }
        }
        // 目录里查不到 = 不认识的工具，按「需要确认」处理（宁可多问一句）
        return true;
    }

    /** 工具中文名，用来在界面上说「正在做什么」 */
    public String labelOf(String toolName) {
        for (AgentToolCatalogRespVO catalog : agentKeyService.getToolCatalog()) {
            if (catalog.getToolName().equals(toolName)) {
                return catalog.getLabel();
            }
        }
        return toolName;
    }

    /** 是否认识这个工具（有目录 + 有执行器） */
    public boolean supports(String toolName) {
        return handlerMap.containsKey(toolName);
    }

    /**
     * 真正执行
     *
     * @param toolName 工具名
     * @param args     模型给出的参数
     * @return 执行结果
     * @throws IllegalArgumentException 工具不认识
     */
    public AgentToolResult execute(String toolName, Map<String, Object> args) {
        AgentToolHandler handler = handlerMap.get(toolName);
        if (handler == null) {
            throw invalidParamException("工具不存在：" + toolName);
        }
        /*
         * 入口权限（saas:stats:query）只说明「能进助手」，不代表「能执行任意工具」。
         * 这里按工具所属业务域再校验一次：设备控制要设备控制权限，记账要财务权限。
         * 模型可能在不经过 buildTools 的情况下直接给出工具名（比如手工 POST /tool/execute），
         * 所以执行口必须自己兜底。
         */
        if (!hasToolPermission(toolName)) {
            throw invalidParamException("无权执行工具：" + toolName);
        }
        /*
         * 用当前登录用户当调用方，而不是某个「机器人账号」。
         * 下游 Service 的实例级授权（getAccessibleInstanceIds）和租户隔离读的正是
         * SecurityContext / TenantContextHolder —— 传真人 id，助手就自动继承这个人能看的数据，
         * 不需要在这里再写一套过滤规则（两套规则早晚漂移）。
         */
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        Long tenantId = TenantContextHolder.getTenantId();
        Long deptId = SecurityFrameworkUtils.getLoginUserDeptId();
        AgentCallContext ctx = new AgentCallContext(userId, tenantId, DEFAULT_MAX_BATCH, "站内助手", deptId);
        return handler.execute(args == null ? new LinkedHashMap<>() : args, ctx);
    }

    /**
     * 把工具返回结果压成模型能读的一段文本
     *
     * 为什么不直接回 JSON：模型对过长 JSON 的利用率很差，而且会把结构原样复述给用户。
     * 这里做一层「先摘要、再附原始数据（截断）」，模型既知道大概，也能在需要时看到细节。
     */
    public String resultToContent(AgentToolResult result) {
        if (result == null) {
            return "（工具没有返回内容）";
        }
        String text;
        try {
            text = JsonUtils.toJsonString(result.getData());
        } catch (Exception e) {
            text = String.valueOf(result.getData());
        }
        if (text == null) {
            text = "null";
        }
        if (text.length() > MAX_TOOL_RESULT_CHARS) {
            /*
             * 截断必须明说「这是片段，不是全部」。
             * 不提示的话模型会把看到的十几行当全集，据此算总数和状态分布 ——
             * 实测编出「共 21 个客户：待量房 3、已量房 4…」，加起来只有 12 个，与库里对不上。
             * 也别让模型为了拿全而重查：轮次有限，重查只会把预算烧完。
             */
            String truncated = text.substring(0, MAX_TOOL_RESULT_CHARS);
            // JSON 数组里一条记录一个 '{'，数它就能估出片段里还剩几条
            int n = Math.max(1, countChar(truncated, '{'));
            text = truncated + "\n\n[结果已截断：只返回了前 " + n + " 条，不是全部。"
                    + "不要根据这个片段推断总数、占比或分布 —— 数量一律看同一份结果里的 total 字段；"
                    + "需要分布/占比请直接回答「数据较多无法精确统计」，或让用户缩小查询范围。]";
        }
        if (result.getBizId() != null) {
            return "操作成功，业务编号 " + result.getBizId() + "。数据：" + text;
        }
        return text;
    }

    /** 数一段文本里某字符出现几次（用来估算截断后还剩几条 JSON 记录） */
    private static int countChar(String text, char target) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }

    /** 工具描述：把目录里的说明 + 风险等级拼一句，模型据此判断该不该用一个工具 */
    private static String describe(AgentToolCatalogRespVO catalog) {
        String desc = catalog.getDescription();
        if ("high".equals(catalog.getRiskLevel())) {
            desc = desc + "（高风险操作，执行前系统会要求用户确认）";
        }
        return desc;
    }
}
