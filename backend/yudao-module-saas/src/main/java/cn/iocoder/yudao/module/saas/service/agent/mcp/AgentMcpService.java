/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.mcp;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentApiKeyDO;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import cn.iocoder.yudao.module.saas.service.agent.AgentChatToolSchema;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentGatewayService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MCP（Model Context Protocol）服务端 —— 让 Claude Desktop / Cursor / 自研 Agent
 * 用一套标准协议发现并调用本系统的工具。
 *
 * <p><b>协议版本</b>：同时支持两代，且不依赖会话（stateless）。MCP 规范用
 * {@code YYYY-MM-DD} 形式的字符串作为协议版本标识（表示规范修订批次，不是日期或构建时间），
 * 客户端不应把它当作「当前日期」解读；能力以 {@code server/discover} 返回的
 * {@code supportedVersions} 为准，文档与页面不写死具体版本标识：
 * <ul>
 *   <li>现代无状态协议（{@link #VERSION_MODERN}）：每个请求自带 {@code _meta} 版本，
 *       服务端无会话状态，可放在普通轮询负载均衡后面；实现 {@code server/discover}。</li>
 *   <li>旧版协议族（以 {@link #VERSION_LEGACY} 为默认）：保留 {@code initialize} 握手，
 *       但服务端不写 session，后续请求同样按 key 鉴权即可。</li>
 * </ul>
 *
 * <p><b>鉴权</b>：复用 Agent 网关的 API Key（{@code X-Api-Key} 或
 * {@code Authorization: Bearer sk-...}）。工具清单按「key 已授权 + 所属板块已启用」
 * 过滤，{@code tools/call} 再走网关的完整校验（策略、配额、限流、金额阈值、审计），
 * 协议层不另造一套权限规则。
 */
@Slf4j
@Service
public class AgentMcpService {

    /** 现代无状态协议版本标识（MCP 规范版本号，规范格式即 YYYY-MM-DD，不是构建日期） */
    public static final String VERSION_MODERN = "2026-07-28";
    /** 兼容的旧版协议族默认版本标识（仅用于 initialize 兼容握手） */
    public static final String VERSION_LEGACY = "2025-11-25";

    private static final List<String> SUPPORTED_VERSIONS = List.of(VERSION_MODERN, VERSION_LEGACY);
    /** 旧版协议族：这些版本都能按「无会话」方式服务，不因为版本号拒绝 */
    private static final Set<String> LEGACY_VERSIONS = Set.of(
            "2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05");

    /** 服务端支持的协议版本列表（供 server/discover 与 workspace.guide 动态引用） */
    public static List<String> supportedVersions() {
        return SUPPORTED_VERSIONS;
    }

    private static final int CODE_PARSE_ERROR = -32700;
    private static final int CODE_INVALID_REQUEST = -32600;
    private static final int CODE_METHOD_NOT_FOUND = -32601;
    private static final int CODE_INTERNAL_ERROR = -32603;
    private static final int CODE_UNAUTHORIZED = -32001;
    private static final int CODE_UNSUPPORTED_VERSION = -32022;

    // 键名与 application.yaml 的 saas.agent.mcp.* 保持一致（1.0.5 写成 saas.mcp.* 导致配置从未生效，1.0.6 修正）
    @Value("${saas.agent.mcp.server-name:open-smart-space}")
    private String serverName;

    @Value("${saas.agent.mcp.server-version:1.2.7}")
    private String serverVersion;

    @Resource
    private AgentKeyService agentKeyService;
    @Resource
    private AgentGatewayService agentGatewayService;

    /** 一次协议调用的结果：HTTP 状态 + JSON-RPC 响应体（通知为空） */
    public record McpResponse(int status, Object body, String protocolVersion) {
    }

    /**
     * 处理一次 MCP 请求。
     *
     * @param rawBody        原始请求体（先自己解析，坏 JSON 才能回 -32700 而不是被框架吞成 400 页面）
     * @param apiKeyHeader   X-Api-Key
     * @param authorization  Authorization（Bearer）
     * @param protocolHeader MCP-Protocol-Version
     */
    public McpResponse handle(String rawBody, String apiKeyHeader, String authorization,
                              String protocolHeader, HttpServletRequest request) {
        String plainKey = resolveKey(apiKeyHeader, authorization);
        if (StrUtil.isBlank(plainKey)) {
            return error(null, CODE_UNAUTHORIZED, "缺少 API Key", null, 401, protocolHeader);
        }
        String ip = ServletUtils.getClientIP(request);
        AgentKeyService.AgentAuthResult auth = agentKeyService.authenticate(plainKey, ip);
        if (!auth.isOk()) {
            // 不区分「不存在 / 停用 / 过期 / IP 不符」：原因只留在审计里，避免变成探测接口
            return error(null, CODE_UNAUTHORIZED, "API Key 无效", null, 401, protocolHeader);
        }

        Map<String, Object> req;
        try {
            // 直接用 ObjectMapper：坏 JSON 是客户端输入错误，不应在服务端打 ERROR 堆栈
            // （JsonUtils.parseObject 会 log.error 并回显原文，既有日志污染也有注入风险）
            req = JsonUtils.getObjectMapper().readValue(rawBody, Map.class);
        } catch (RuntimeException e) {
            return error(null, CODE_PARSE_ERROR, "请求体不是合法 JSON", null, 400, protocolHeader);
        }
        if (req == null) {
            return error(null, CODE_PARSE_ERROR, "请求体为空", null, 400, protocolHeader);
        }

        Object id = req.get("id");
        Object methodRaw = req.get("method");
        if (!(methodRaw instanceof String method) || StrUtil.isBlank(method)) {
            return error(id, CODE_INVALID_REQUEST, "缺少 method", null, 400, protocolHeader);
        }
        Map<String, Object> params = asMap(req.get("params"));
        boolean notification = !req.containsKey("id");

        String metaVersion = metaVersion(params);
        if (protocolHeader != null && metaVersion != null && !protocolHeader.equals(metaVersion)) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reason", "HeaderMismatch");
            data.put("header", protocolHeader);
            data.put("body", metaVersion);
            return error(id, CODE_INVALID_REQUEST, "协议版本头与请求体不一致", data, 400, protocolHeader);
        }
        String requested = StrUtil.isNotBlank(metaVersion) ? metaVersion : protocolHeader;
        if (StrUtil.isNotBlank(requested)
                && !SUPPORTED_VERSIONS.contains(requested) && !LEGACY_VERSIONS.contains(requested)) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("supported", SUPPORTED_VERSIONS);
            data.put("requested", requested);
            return error(id, CODE_UNSUPPORTED_VERSION, "不支持的协议版本", data, 400, requested);
        }

        // 通知没有响应体，按规范回 202
        if (notification) {
            return new McpResponse(202, null, negotiated(requested));
        }

        AgentApiKeyDO key = auth.getKey();
        // 与 /gateway/invoke 保持同一道租户校验：key 属于 A 租户时，不能带 B 租户的
        // tenant-id 头调用。bindCaller 虽然会把上下文切回 key 的租户，但显式拒绝
        // 可以避免「头写 B、实际操作 A」的审计歧义，也防止未来改动引入越权。
        Long requestTenantId = TenantContextHolder.getTenantId();
        if (requestTenantId != null && !requestTenantId.equals(key.getTenantId())) {
            return error(null, CODE_UNAUTHORIZED, "API Key 无效", null, 401, protocolHeader);
        }
        switch (method) {
            case "server/discover":
                return ok(id, discoverResult(), protocolHeader);
            case "initialize":
                return ok(id, initializeResult(requested), protocolHeader);
            case "ping":
                return ok(id, Map.of(), protocolHeader);
            case "tools/list":
                return ok(id, toolsList(key), protocolHeader);
            case "tools/call":
                return ok(id, toolsCall(key, params, ip, request), protocolHeader);
            default:
                // 现代协议要求未知方法回 404 + -32601；旧版客户端只认 200，按请求头判断
                int status = StrUtil.isNotBlank(protocolHeader) ? 404 : 200;
                return error(id, CODE_METHOD_NOT_FOUND, "未知方法：" + method, null, status, protocolHeader);
        }
    }

    // ==================== 协议方法 ====================

    /**
     * server/discover（现代协议必需）：一次返回版本、能力与身份。
     * 客户端不必先握手，也就可以把请求打到任意实例。
     */
    private Map<String, Object> discoverResult() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resultType", "complete");
        result.put("supportedVersions", SUPPORTED_VERSIONS);
        result.put("capabilities", capabilities());
        result.put("_meta", Map.of("io.modelcontextprotocol/serverInfo", serverInfo()));
        result.put("instructions", "本服务器提供智能空间平台的业务工具（客户、产品、方案、项目、设备、财务等）。"
                + "新接入请先调用 workspace.guide 获取各板块工作流与限制；3D 空间包导入后用 package.list / package.get 读取 handoff 与 shell，"
                + "再按 binding.propose → binding.set → object.transform → scene.bind → scene.activate(dryRun=true 优先) 接管。"
                + "工具是否可见取决于 API Key 的授权与所属板块开关；写操作可能要求人工确认。");
        result.put("ttlMs", 60_000);
        result.put("cacheScope", "private");
        return result;
    }

    /**
     * 旧版 initialize：保留握手形状，但不建立会话；后续请求仍按 key 鉴权。
     *
     * <p>initialize 是「旧版客户端」的入口，没声明版本时不能回现代无状态版本 ——
     * 旧客户端不认识现代版本标识，会直接判定握手失败，默认回到旧版协议族默认版本。
     */
    private Map<String, Object> initializeResult(String requested) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion",
                StrUtil.isNotBlank(requested) && LEGACY_VERSIONS.contains(requested)
                        ? requested : VERSION_LEGACY);
        result.put("capabilities", capabilities());
        result.put("serverInfo", serverInfo());
        result.put("instructions", "无会话 MCP 服务端：initialize 仅用于旧版客户端兼容，"
                + "后续 tools/list、tools/call 直接携带 API Key 即可。"
                + "建议先调用 workspace.guide 获取全板块流程；3D 空间包用 package.get 读取 shell 与 handoff 后按下一步建议接管。");
        return result;
    }

    /**
     * tools/list：只返回「有执行器 + key 已授权 + 板块已启用」的工具。
     *
     * <p>顺序固定为目录顺序：客户端会缓存工具列表，顺序抖动会让上游 prompt 缓存失效。
     */
    private Map<String, Object> toolsList(AgentApiKeyDO key) {
        Set<String> granted = new LinkedHashSet<>();
        for (AgentToolRespVO tool : agentKeyService.getToolList(key.getRobotUserId())) {
            if (Boolean.TRUE.equals(tool.getEnabled())) {
                granted.add(tool.getToolName());
            }
        }
        List<Map<String, Object>> tools = new ArrayList<>();
        for (AgentToolCatalogRespVO item : agentKeyService.getToolCatalog()) {
            String name = item.getToolName();
            if (!granted.contains(name)
                    || Boolean.FALSE.equals(item.getModuleEnabled())
                    || !agentGatewayService.supports(name)) {
                continue;
            }
            Map<String, Object> tool = new LinkedHashMap<>();
            tool.put("name", name);
            tool.put("title", item.getLabel());
            tool.put("description", item.getDescription());
            // 所属板块：客户端据此按板块分组展示与提示；模块无归属（如 workspace.guide）时为 null
            tool.put("module", item.getModule());
            tool.put("moduleName", item.getModuleName());
            tool.put("moduleEnabled", item.getModuleEnabled());
            tool.put("inputSchema", AgentChatToolSchema.parameters(name));
            Map<String, Object> annotations = new LinkedHashMap<>();
            annotations.put("readOnlyHint", "low".equals(item.getRiskLevel()));
            annotations.put("destructiveHint", "high".equals(item.getRiskLevel()));
            tool.put("annotations", annotations);
            tools.add(tool);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resultType", "complete");
        result.put("tools", tools);
        result.put("ttlMs", 30_000);
        result.put("cacheScope", "private");
        return result;
    }

    /**
     * tools/call：交给网关执行，协议层只负责把业务异常翻译成 isError 结果。
     *
     * <p>业务拒绝（未授权、需确认、参数不合法）不是协议错误 —— 按 MCP 约定
     * 返回 200 + {@code isError=true}，模型才能读到原因并换一种做法。
     */
    private Map<String, Object> toolsCall(AgentApiKeyDO key, Map<String, Object> params,
                                          String ip, HttpServletRequest request) {
        String name = params.get("name") instanceof String s ? s : null;
        if (StrUtil.isBlank(name)) {
            return toolError("缺少工具名 name");
        }
        Map<String, Object> arguments = asMap(params.get("arguments"));
        try {
            AgentInvokeRespVO resp = agentGatewayService.executeWithKey(key, name, arguments, ip, request);
            String text = toJson(resp.getData());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("resultType", "complete");
            result.put("content", List.of(Map.of("type", "text", "text", text)));
            if (resp.getData() != null) {
                result.put("structuredContent", resp.getData());
            }
            result.put("isError", false);
            return result;
        } catch (ServiceException e) {
            return toolError(e.getMessage());
        } catch (RuntimeException e) {
            log.warn("[mcp][tools/call({}) 执行异常]", name, e);
            return toolError("工具执行失败，请稍后重试或联系管理员");
        }
    }

    // ==================== 工具方法 ====================

    private static Map<String, Object> toolError(String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resultType", "complete");
        result.put("content", List.of(Map.of("type", "text", "text", message)));
        result.put("isError", true);
        return result;
    }

    private static Map<String, Object> capabilities() {
        return Map.of("tools", Map.of("listChanged", false));
    }

    private Map<String, Object> serverInfo() {
        return Map.of("name", serverName, "version", serverVersion);
    }

    private static String metaVersion(Map<String, Object> params) {
        Map<String, Object> meta = asMap(params.get("_meta"));
        Object value = meta.get("io.modelcontextprotocol/protocolVersion");
        return value instanceof String s ? s : null;
    }

    /** 客户端声明现代版本就给现代版本；要旧版就给旧版；没声明按现代版本服务 */
    private static String negotiated(String requested) {
        if (StrUtil.isBlank(requested)) {
            return VERSION_MODERN;
        }
        return LEGACY_VERSIONS.contains(requested) ? requested : VERSION_MODERN;
    }

    private static String resolveKey(String apiKeyHeader, String authorization) {
        if (StrUtil.isNotBlank(apiKeyHeader)) {
            return apiKeyHeader.trim();
        }
        if (StrUtil.isNotBlank(authorization) && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authorization.substring(7).trim();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String toJson(Object value) {
        if (value == null) {
            return "{}";
        }
        if (value instanceof String s) {
            return s;
        }
        try {
            return JsonUtils.toJsonString(value);
        } catch (RuntimeException e) {
            return String.valueOf(value);
        }
    }

    private static McpResponse ok(Object id, Object result, String protocolVersion) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "2.0");
        body.put("id", id);
        body.put("result", result);
        return new McpResponse(200, body, negotiated(protocolVersion));
    }

    private static McpResponse error(Object id, int code, String message, Object data,
                                     int status, String protocolVersion) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        if (data != null) {
            error.put("data", data);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "2.0");
        body.put("id", id);
        body.put("error", error);
        return new McpResponse(status, body, negotiated(protocolVersion));
    }

}