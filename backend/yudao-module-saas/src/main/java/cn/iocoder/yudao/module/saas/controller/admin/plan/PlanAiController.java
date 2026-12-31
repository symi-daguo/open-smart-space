/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAiDraftRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAiStatusRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanAiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 方案 AI 生成（调 A 对接位）")
@RestController
@RequestMapping("/saas/plan")
@Validated
public class PlanAiController {

    @Resource
    private PlanAiService planAiService;

    @GetMapping("/ai/status")
    @Operation(summary = "获得方案 AI 生成对接位状态", description = "未配置 AISERVICE_BASE_URL / AISERVICE_API_KEY 时 enabled=false，方案页不显示入口")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanAiStatusRespVO> getAiStatus() {
        return success(planAiService.getStatus());
    }

    @PostMapping("/{id}/ai-draft")
    @Operation(summary = "调用 A 侧 AI 生成方案草稿", description = "调 A 的 orders/intake → orders/{id}/draft-plan，把 A 方案 id / 封面图回填到 B 的扩展字段；不写回 A 库")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanAiDraftRespVO> generateAiDraft(
            @Parameter(description = "方案编号", required = true) @PathVariable("id") Long id) {
        return success(planAiService.generateAiDraft(id));
    }
}
