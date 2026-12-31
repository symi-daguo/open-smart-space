/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionSubmitReqVO;
import cn.iocoder.yudao.module.saas.service.project.ProjectInspectionService;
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
 * 管理后台 - 项目巡检单
 *
 * 端点分组：
 *   单据 CRUD   /saas/project/inspection/{create,update,get,page}
 *   提交巡检     PUT /saas/project/inspection/submit（不合格项自动生成整改项）
 *   整改推进     PUT /saas/project/inspection/issue/update-status
 *   作废         PUT /saas/project/inspection/cancel
 */
@Tag(name = "管理后台 - 项目巡检单")
@RestController
@RequestMapping("/saas/project/inspection")
@Validated
public class ProjectInspectionController {

    @Resource
    private ProjectInspectionService inspectionService;

    @PostMapping("/create")
    @Operation(summary = "创建巡检单", description = "创建后状态为待巡检，巡检项在提交时录入")
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:create')")
    public CommonResult<Long> createInspection(@Valid @RequestBody ProjectInspectionSaveReqVO createReqVO) {
        return success(inspectionService.createInspection(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改巡检单", description = "仅待巡检可改")
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:update')")
    public CommonResult<Boolean> updateInspection(@Valid @RequestBody ProjectInspectionSaveReqVO updateReqVO) {
        inspectionService.updateInspection(updateReqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得巡检单分页", description = "不返回巡检项与整改项，列表只展示头字段")
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:query')")
    public CommonResult<PageResult<ProjectInspectionRespVO>> getInspectionPage(
            @Valid ProjectInspectionPageReqVO pageReqVO) {
        return success(inspectionService.getInspectionPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得巡检单详情", description = "含巡检项（jsonb）与整改项列表")
    @Parameter(name = "id", description = "巡检单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:query')")
    public CommonResult<ProjectInspectionRespVO> getInspection(@RequestParam("id") Long id) {
        return success(inspectionService.getInspection(id));
    }

    @PutMapping("/submit")
    @Operation(summary = "提交巡检结果",
            description = "待巡检 → 已巡检（全合格）/ 有整改项（存在不合格项，逐项生成整改项）")
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:submit')")
    public CommonResult<Boolean> submitInspection(@Valid @RequestBody ProjectInspectionSubmitReqVO reqVO) {
        inspectionService.submitInspection(reqVO);
        return success(true);
    }

    @PutMapping("/issue/update-status")
    @Operation(summary = "推进整改项状态",
            description = "待整改 → 已整改 → 已复检；该单全部整改项 ≥ 已整改 时巡检单自动转整改完成")
    @Parameter(name = "issueId", description = "整改项编号", required = true)
    @Parameter(name = "status", description = "2 已整改 / 3 已复检", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:rework')")
    public CommonResult<Boolean> updateIssueStatus(@RequestParam("issueId") Long issueId,
                                                   @RequestParam("status") Integer status,
                                                   @RequestParam(value = "recheckNo", required = false) String recheckNo,
                                                   @RequestParam(value = "remark", required = false) String remark) {
        inspectionService.updateIssueStatus(issueId, status, recheckNo, remark);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废巡检单", description = "待巡检/已巡检 → 已作废；已有整改项的不可作废")
    @Parameter(name = "id", description = "巡检单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:inspection:cancel')")
    public CommonResult<Boolean> cancelInspection(@RequestParam("id") Long id,
                                                  @RequestParam(value = "reason", required = false) String reason) {
        inspectionService.cancelInspection(id, reason);
        return success(true);
    }

}
