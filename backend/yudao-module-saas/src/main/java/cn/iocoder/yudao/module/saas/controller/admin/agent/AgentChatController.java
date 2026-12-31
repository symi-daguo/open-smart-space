/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolExecuteReqVO;
import cn.iocoder.yudao.module.saas.service.agent.AgentChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * AI 助手（站内）
 *
 * 和 {@code /saas/agent/gateway/*} 的区别：
 *   那边是「外部 Agent 通过 API Key 调我们的工具」，按 key 策略鉴权 + 全量审计；
 *   这里是「人对着窗口问业务问题」，身份用当前登录用户，数据边界就是他本人能看的范围。
 *
 * 两者共用同一批工具执行器，但站内助手有两道额外闸门：
 *   ① 模型配置里 allowedTools 限定的板块之外，工具根本不告诉模型；
 *   ② 会改变现场或账目的写操作不自动执行，返回 pending 等用户点确认。
 */
@Tag(name = "管理后台 - AI 助手")
@RestController
@RequestMapping("/saas/agent/chat")
public class AgentChatController {

    @Resource
    private AgentChatService agentChatService;

    @GetMapping("/status")
    @Operation(summary = "助手是否可用", description = "未配置模型时返回 available=false 与原因，前端据此显示提示而不是发空请求")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<Map<String, Object>> getStatus() {
        return CommonResult.success(agentChatService.getStatus());
    }

    @PostMapping
    @Operation(summary = "对话",
            description = "基于经营看板数据 + 9 个工具回答。查询类工具自动执行；"
                    + "写操作返回 pending 等用户确认，不会自己改数据")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<Map<String, Object>> chat(@Valid @RequestBody AgentChatReqVO reqVO) {
        return CommonResult.success(agentChatService.chat(
                reqVO.getMessage(), reqVO.getHistory(), reqVO.getSessionId(),
                reqVO.getCustomerId(), reqVO.getProjectId()));
    }

    @PostMapping("/tool/execute")
    @Operation(summary = "执行已确认的工具动作",
            description = "客户端点「确认执行」后调用。参数原样使用对话返回的 pending[].args，不重新生成")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<Map<String, Object>> executeTool(@Valid @RequestBody AgentToolExecuteReqVO reqVO) {
        return CommonResult.success(agentChatService.executeConfirmedTool(reqVO.getToolName(), reqVO.getArgs()));
    }
}
