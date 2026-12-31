/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementPlanDraftReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementPlanDraftRespVO;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 需求确认单转方案草稿")
@RestController
@RequestMapping("/saas/customer/requirement")
@Validated
public class RequirementController {

    @Resource
    private ReceptionService receptionService;

    @PostMapping("/{id}/plan-draft")
    @Operation(summary = "由已确认的需求确认单生成或复用方案草稿")
    @Parameter(name = "id", description = "需求确认单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:update') and @ss.hasPermission('saas:plan:create')")
    public CommonResult<RequirementPlanDraftRespVO> generatePlanDraft(
            @PathVariable("id") Long id,
            @RequestBody(required = false) RequirementPlanDraftReqVO reqVO) {
        boolean force = reqVO != null && Boolean.TRUE.equals(reqVO.getForce());
        return success(receptionService.generatePlanDraft(id, force));
    }

}