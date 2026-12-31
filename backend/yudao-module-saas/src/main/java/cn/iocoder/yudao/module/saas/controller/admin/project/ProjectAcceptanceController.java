/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.saas.service.project.ProjectAcceptanceService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 项目验收单
 *
 * 端点分组：
 *   单据 CRUD     /saas/project/acceptance/{create,update,get,page}
 *   提交确认       PUT /saas/project/acceptance/submit
 *   确认结论       PUT /saas/project/acceptance/confirm（通过时回写项目状态）
 *   作废           PUT /saas/project/acceptance/cancel
 *
 * 每个动作一个端点、一个权限点，不做成 update?id=&status=：
 *   确认结论要回写项目状态、提交要补验收时间、不通过要强制填整改项，
 *   合并成一个「改状态」接口，这三件事一定会在某次改动里漏掉（与 StockTakeController 同一套理由）。
 */
@Tag(name = "管理后台 - 项目验收单")
@RestController
@RequestMapping("/saas/project/acceptance")
@Validated
public class ProjectAcceptanceController {

    @Resource
    private ProjectAcceptanceService acceptanceService;

    @PostMapping("/create")
    @Operation(summary = "创建验收单", description = "同一项目同一阶段只能有一张有效验收单（草稿/待确认/已通过）")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:create')")
    public CommonResult<Long> createAcceptance(@Valid @RequestBody ProjectAcceptanceSaveReqVO createReqVO) {
        return success(acceptanceService.createAcceptance(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改验收单", description = "仅草稿可改")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:update')")
    public CommonResult<Boolean> updateAcceptance(@Valid @RequestBody ProjectAcceptanceSaveReqVO updateReqVO) {
        acceptanceService.updateAcceptance(updateReqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得验收单分页", description = "带项目名称、制单人、确认人姓名")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:query')")
    public CommonResult<PageResult<ProjectAcceptanceRespVO>> getAcceptancePage(
            @Valid ProjectAcceptancePageReqVO pageReqVO) {
        return success(acceptanceService.getAcceptancePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得验收单详情", description = "含现场照片数组")
    @Parameter(name = "id", description = "验收单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:query')")
    public CommonResult<ProjectAcceptanceRespVO> getAcceptance(@RequestParam("id") Long id) {
        return success(acceptanceService.getAcceptance(id));
    }

    @PutMapping("/submit")
    @Operation(summary = "提交确认", description = "草稿 → 待确认；验收时间未填时取提交时间")
    @Parameter(name = "id", description = "验收单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:submit')")
    public CommonResult<Boolean> submitAcceptance(@RequestParam("id") Long id) {
        acceptanceService.submitAcceptance(id);
        return success(true);
    }

    @PutMapping("/confirm")
    @Operation(summary = "确认验收结论", description = "待确认 → 已通过/需整改/不通过；通过时回写项目状态（最终阶段→已完成，其余→施工中）")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:confirm')")
    public CommonResult<Boolean> confirmAcceptance(@Valid @RequestBody ProjectAcceptanceConfirmReqVO reqVO) {
        acceptanceService.confirmAcceptance(reqVO);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废验收单", description = "草稿/待确认 → 已作废；结论态（已通过/需整改/不通过）不可作废")
    @Parameter(name = "id", description = "验收单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:cancel')")
    public CommonResult<Boolean> cancelAcceptance(@RequestParam("id") Long id,
                                                  @RequestParam(value = "reason", required = false) String reason) {
        acceptanceService.cancelAcceptance(id, reason);
        return success(true);
    }

}
