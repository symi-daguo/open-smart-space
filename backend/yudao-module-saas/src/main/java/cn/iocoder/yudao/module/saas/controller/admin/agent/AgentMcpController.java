/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.service.agent.mcp.AgentMcpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MCP 服务端（Model Context Protocol）
 *
 * <p><b>为什么是 @PermitAll</b>：调用方是外部 Agent 程序，没有后台登录态；
 * 鉴权在 {@link AgentMcpService} 里用 API Key 完成（与 /agent/gateway/invoke 同一套 key）。
 * 只放行 {@code /saas/agent/mcp} 这一个 POST 入口，没有放开整个 /saas/agent/**。
 *
 * <p><b>为什么返回 String 而不是 CommonResult</b>：MCP 是 JSON-RPC 2.0 协议，
 * 响应结构由协议规定（result / error），不能再包一层 {code,data,msg}，
 * 否则 Claude Desktop、Cursor 这类标准客户端无法解析。
 */
@Tag(name = "Agent 网关 - MCP 服务端")
@RestController
@RequestMapping("/saas/agent")
@Validated
@PermitAll
public class AgentMcpController {

    @Resource
    private AgentMcpService agentMcpService;

    @PostMapping(value = "/mcp", produces = MediaType.APPLICATION_JSON_VALUE)
    // 不记录请求体：tools/call 的 arguments 可能含客户手机号、地址等个人信息。
    // 工具名、耗时、结果码由 Agent 审计表记录，排障不依赖访问日志里的原文。
    @ApiAccessLog(requestEnable = false)
    @Operation(summary = "MCP JSON-RPC 入口",
            description = "支持 server/discover、initialize、ping、tools/list、tools/call；"
                    + "鉴权用 X-Api-Key 或 Authorization: Bearer")
    @Parameter(name = "X-Api-Key", description = "创建 Key 时返回的明文（sk- 开头）", required = false)
    public ResponseEntity<String> mcp(
            @RequestBody(required = false) String body,
            @RequestHeader(value = "X-Api-Key", required = false) String apiKey,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "MCP-Protocol-Version", required = false) String protocolVersion,
            HttpServletRequest request) {
        AgentMcpService.McpResponse response = agentMcpService.handle(
                body, apiKey, authorization, protocolVersion, request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(response.status())
                .contentType(MediaType.APPLICATION_JSON)
                .header("MCP-Protocol-Version", response.protocolVersion());
        return response.body() == null
                ? builder.build()
                : builder.body(JsonUtils.toJsonString(response.body()));
    }

}