/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentGatewayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * Agent 网关 - 工具调用
 *
 * <b>为什么是 @PermitAll</b>
 *   调用方是机器人程序，没有后台登录态。鉴权靠 X-Api-Key 在 Service 层做
 *   （前缀定位 → SHA-256 常量时间比对 → IP 白名单 → 策略 → 配额 → 限流）。
 *   这和 ScreenPublicController 是同一套思路：**明确只放行这一个入口**，
 *   而不是把整个 /saas/agent/** 放开。
 *
 * <b>和管理面 AgentController 的分工</b>
 *   AgentController（/saas/agent/key|tool|policy|audit）是给人用的，走 saas:agent:* 权限；
 *   本类（/saas/agent/gateway/invoke）是给机器用的，走 API Key。
 *   两者不共用权限校验，避免「给人开的按钮权限」被机器继承。
 */
@Tag(name = "Agent 网关 - 工具调用")
@RestController
@RequestMapping("/saas/agent/gateway")
@Validated
@PermitAll
public class AgentGatewayController {

    @Resource
    private AgentGatewayService agentGatewayService;

    @PostMapping("/invoke")
    @Operation(summary = "调用工具",
            description = "鉴权用 X-Api-Key 请求头；返回结构与工具相关。失败一律返回统一错误码，不区分具体原因")
    @Parameter(name = "X-Api-Key", description = "创建 Key 时返回的明文（sk- 开头 35 位）", required = true)
    public CommonResult<AgentInvokeRespVO> invoke(
            @RequestHeader(value = "X-Api-Key", required = false) String apiKey,
            @RequestHeader(value = "tenant-id", required = false) String headerTenantId,
            @Valid @RequestBody AgentInvokeReqVO reqVO,
            HttpServletRequest request) {
        // IP 取连接而不是请求体：请求体里的 ip 是调用方自己填的，拿它判白名单等于白名单形同虚设。
        // ServletUtils.getClientIP 已处理 X-Forwarded-For / X-Real-IP 两种反代头。
        String ip = ServletUtils.getClientIP(request);
        Long tenantId = parseTenantId(headerTenantId);
        /*
         * 缺租户标识是调用方请求问题，应该得到明确的 400，而不是让 Service 内部
         * 查库时撞上「租户上下文为空」抛 NPE 变成 500。TenantSecurityWebFilter 正常会先拦，
         * 这里再兜一层，覆盖网关被前置代理改写过路径等过滤器没生效的场景。
         */
        if (tenantId == null && TenantContextHolder.getTenantId() == null) {
            agentGatewayService.auditMalformedRequest(apiKey, null, ip, "MissingTenantId");
            return CommonResult.error(400, "缺少租户标识（tenant-id），无法处理请求");
        }
        return success(agentGatewayService.invoke(apiKey, reqVO, ip, tenantId, request));
    }

    /**
     * 请求还没进业务代码就失败时的兜底 —— 必须留痕，否则畸形请求可无限探测而不留记录。
     *
     * 捕获两类：
     *   MethodArgumentNotValidException —— toolName 为空等 @Valid 失败
     *   HttpMessageNotReadableException —— 请求体不是合法 JSON
     *
     * 配合 AgentGatewayService#auditMalformedRequest：审计里会有一条
     * tool_name = "gateway.malformed"、result_code = 214 的记录。
     */
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public CommonResult<?> handleMalformedRequest(Exception ex, HttpServletRequest request) {
        String apiKey = request.getHeader("X-Api-Key");
        agentGatewayService.auditMalformedRequest(apiKey,
                parseTenantId(request.getHeader("tenant-id")),
                ServletUtils.getClientIP(request), ex.getClass().getSimpleName());
        if (ex instanceof MethodArgumentNotValidException invalid) {
            String detail = invalid.getBindingResult().getFieldErrors().stream()
                    .findFirst()
                    .map(error -> error.getDefaultMessage())
                    .orElse("请求参数不正确");
            return CommonResult.error(400, detail);
        }
        // 不打原始异常内容：里面可能带整段请求体，而请求体里可能有敏感参数
        return CommonResult.error(400, "请求体不是合法 JSON");
    }

    /** tenant-id 头可能是任何字符串，解析失败按「没带」处理（审计会落 tenant_id = 0） */
    private Long parseTenantId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

}
