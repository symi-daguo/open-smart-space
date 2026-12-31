/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmProviderRespVO;
import cn.iocoder.yudao.module.saas.service.agent.AgentLlmConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 大模型配置
 *
 * 单独一个 Controller 而不是塞进 AgentController：
 * AgentController 已经管 Key / 工具 / 策略 / 审计四件事，再加模型配置会破 300 行，
 * 而且「配哪个模型」和「发哪个 Key」是两组完全不同的权限，分开更好授权。
 *
 * 支持的模型：
 *   - 云端：DeepSeek / 通义千问 / 月之暗面 / 智谱 / 百川 / OpenAI / 任意 OpenAI 兼容中转
 *   - 本地：Ollama / vLLM / LM Studio（只要给的是 OpenAI 兼容地址就能接）
 */
@Tag(name = "管理后台 - 大模型配置")
@RestController
@RequestMapping("/saas/agent/llm")
@Validated
public class AgentLlmController {

    @Resource
    private AgentLlmConfigService agentLlmConfigService;

    @GetMapping("/providers")
    @Operation(summary = "获得厂商预设清单", description = "内置常量：国内外常见厂商 + 本地部署方案")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<List<AgentLlmProviderRespVO>> getProviders() {
        return success(agentLlmConfigService.getProviders());
    }

    @GetMapping("/list")
    @Operation(summary = "获得模型配置列表", description = "含停用的配置，按默认优先排序")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<List<AgentLlmConfigRespVO>> getConfigList() {
        return success(agentLlmConfigService.getConfigList());
    }

    @GetMapping("/get")
    @Operation(summary = "获得模型配置详情")
    @Parameter(name = "id", description = "配置编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<AgentLlmConfigRespVO> getConfig(@RequestParam("id") Long id) {
        return success(agentLlmConfigService.getConfig(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增模型配置", description = "第一条自动成为默认模型")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:create')")
    public CommonResult<Long> createConfig(@Valid @RequestBody AgentLlmConfigSaveReqVO reqVO) {
        return success(agentLlmConfigService.createConfig(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改模型配置", description = "apiKey 留空表示不修改，不会把掩码写回库里")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:update')")
    public CommonResult<Boolean> updateConfig(@Valid @RequestBody AgentLlmConfigSaveReqVO reqVO) {
        agentLlmConfigService.updateConfig(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除模型配置", description = "删掉默认模型时会自动从启用的配置里挑一条顶上")
    @Parameter(name = "id", description = "配置编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:delete')")
    public CommonResult<Boolean> deleteConfig(@RequestParam("id") Long id) {
        agentLlmConfigService.deleteConfig(id);
        return success(true);
    }

    @PutMapping("/update-enabled")
    @Operation(summary = "启用 / 停用模型配置")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:update')")
    public CommonResult<Boolean> updateEnabled(@RequestParam("id") Long id,
                                               @RequestParam("enabled") Boolean enabled) {
        agentLlmConfigService.updateEnabled(id, enabled);
        return success(true);
    }

    @PutMapping("/set-default")
    @Operation(summary = "设为默认模型", description = "同一租户同时只有一条默认；未启用的不能设默认")
    @Parameter(name = "id", description = "配置编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:update')")
    public CommonResult<Boolean> setDefault(@RequestParam("id") Long id) {
        agentLlmConfigService.setDefault(id);
        return success(true);
    }

    @GetMapping("/test")
    @Operation(summary = "测试连接", description = "先试 /models，不通再发一次最小对话；返回耗时与失败原因")
    @Parameter(name = "id", description = "配置编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:test')")
    public CommonResult<Map<String, Object>> testConnection(@RequestParam("id") Long id) {
        return success(agentLlmConfigService.testConnection(id));
    }
}
