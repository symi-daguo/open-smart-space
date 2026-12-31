/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanReceiveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanSummaryRespVO;
import cn.iocoder.yudao.module.saas.service.finance.ReceivablePlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 应收台账")
@RestController
@RequestMapping("/saas/finance/receivable")
@Validated
public class ReceivablePlanController {

    @Resource
    private ReceivablePlanService receivablePlanService;

    @GetMapping("/page")
    @Operation(summary = "获得应收台账分页")
    @PreAuthorize("@ss.hasPermission('fms:receivable:query')")
    public CommonResult<PageResult<ReceivablePlanRespVO>> getPlanPage(@Valid ReceivablePlanPageReqVO reqVO) {
        return success(receivablePlanService.getPlanPage(reqVO));
    }

    @GetMapping("/summary")
    @Operation(summary = "应收汇总与账龄分布", description = "可按项目 / 客户过滤；只统计未收清节点的账龄")
    @PreAuthorize("@ss.hasPermission('fms:receivable:query')")
    public CommonResult<ReceivablePlanSummaryRespVO> getSummary(
            @Parameter(name = "projectId", description = "关联项目编号") @RequestParam(value = "projectId", required = false) Long projectId,
            @Parameter(name = "customerId", description = "关联客户编号") @RequestParam(value = "customerId", required = false) Long customerId) {
        return success(receivablePlanService.getSummary(projectId, customerId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得应收节点详情")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('fms:receivable:query')")
    public CommonResult<ReceivablePlanRespVO> getPlan(@RequestParam("id") Long id) {
        return success(receivablePlanService.getPlan(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新建应收节点")
    @PreAuthorize("@ss.hasPermission('fms:receivable:create')")
    public CommonResult<Long> createPlan(@Valid @RequestBody ReceivablePlanSaveReqVO reqVO) {
        return success(receivablePlanService.createPlan(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改应收节点", description = "仅待收 / 部分收款节点可改；应收金额不能小于已收金额")
    @PreAuthorize("@ss.hasPermission('fms:receivable:update')")
    public CommonResult<Boolean> updatePlan(@Valid @RequestBody ReceivablePlanSaveReqVO reqVO) {
        receivablePlanService.updatePlan(reqVO);
        return success(true);
    }

    @PostMapping("/receive")
    @Operation(summary = "收款登记", description = "累加已收金额；收满置为已收清")
    @PreAuthorize("@ss.hasPermission('fms:receivable:receive')")
    public CommonResult<Boolean> registerReceive(@Valid @RequestBody ReceivablePlanReceiveReqVO reqVO) {
        receivablePlanService.registerReceive(reqVO);
        return success(true);
    }

    @PostMapping("/cancel")
    @Operation(summary = "作废应收节点", description = "仅未产生收款记录的节点可作废")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('fms:receivable:cancel')")
    public CommonResult<Boolean> cancelPlan(@RequestParam("id") Long id) {
        receivablePlanService.cancelPlan(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除应收节点", description = "逻辑删除；仅待收未收款或已作废节点可删")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('fms:receivable:delete')")
    public CommonResult<Boolean> deletePlan(@RequestParam("id") Long id) {
        receivablePlanService.deletePlan(id);
        return success(true);
    }
}
