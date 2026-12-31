/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilityRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilitySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilityStatusRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.saas.service.agent.AiCapabilityService;
import cn.iocoder.yudao.module.saas.service.agent.AiUsageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - AI 用量账本与能力配置。
 *
 * <p>权限复用大模型的查询 / 更新点，不新增菜单种子：
 * 查询走 {@code saas:agent:llm:query}，记账 / 保存走 {@code saas:agent:llm:update}。
 */
@Tag(name = "管理后台 - AI 用量与能力")
@RestController
@RequestMapping("/saas/ai")
@Validated
public class AiController {

    @Resource
    private AiUsageService aiUsageService;
    @Resource
    private AiCapabilityService aiCapabilityService;

    // ==================== 用量账本 ====================

    @PostMapping("/usage/record")
    @Operation(summary = "记一条 AI 用量", description = "同 requestId 幂等，重复上报不重复累计")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:update')")
    public CommonResult<Long> recordUsage(@Valid @RequestBody AiUsageRecordReqVO reqVO) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return success(aiUsageService.record(reqVO, userId));
    }

    @GetMapping("/usage/page")
    @Operation(summary = "AI 用量分页")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<PageResult<AiUsageRecordRespVO>> pageUsage(@Valid AiUsageRecordPageReqVO reqVO) {
        return success(aiUsageService.page(reqVO));
    }

    @GetMapping("/usage/summary")
    @Operation(summary = "AI 用量汇总", description = "按天 / 按场景聚合；days 夹到 1..90")
    @Parameter(name = "days", description = "统计天数，默认 7")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<AiUsageSummaryRespVO> summaryUsage(@RequestParam(value = "days", required = false) Integer days) {
        return success(aiUsageService.summary(days));
    }

    // ==================== 能力配置 ====================

    @GetMapping("/capability/list")
    @Operation(summary = "AI 能力配置列表", description = "固定 llm / asr / ocr 三项；apiKey 仅返回掩码")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<List<AiCapabilityRespVO>> listCapabilities() {
        return success(aiCapabilityService.list());
    }

    @PutMapping("/capability/save")
    @Operation(summary = "保存 AI 能力配置", description = "apiKey 留空保留原值，__CLEAR__ 清空；按 (租户, 能力) upsert")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:update')")
    public CommonResult<Boolean> saveCapability(@Valid @RequestBody AiCapabilitySaveReqVO reqVO) {
        return success(aiCapabilityService.save(reqVO));
    }

    @GetMapping("/capability/status")
    @Operation(summary = "AI 能力状态", description = "llm 已配置即可用；asr / ocr 探 /health；返回 checkedAt + llm/asr/ocr")
    @PreAuthorize("@ss.hasPermission('saas:agent:llm:query')")
    public CommonResult<AiCapabilityStatusRespVO> capabilityStatus() {
        return success(aiCapabilityService.status());
    }
}
