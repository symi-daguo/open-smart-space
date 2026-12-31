/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionSaveReqVO;
import cn.iocoder.yudao.module.saas.service.purchase.PurchaseRequisitionService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 要货单 Controller
 *
 * 每个状态动作一个端点、一个权限点，不做成 update?id=&status=：
 *   - 「提交」是现场的人（项目经理/施工员），「审批」是店长/采购负责人，
 *     合并之后权限没办法按动作收紧；
 *   - 「转采购单」不是改状态，它还会生成一张采购单，混在通用更新里最容易漏。
 *
 * 通过与驳回共用 approve 权限点：驳回也是审批人的动作，
 * 再拆一个 reject 权限，实际配置时永远会和 approve 一起给，只是多一行菜单。
 */
@Tag(name = "管理后台 - 要货单")
@RestController
@RequestMapping("/saas/purchase/requisition")
@Validated
public class PurchaseRequisitionController {

    @Resource
    private PurchaseRequisitionService requisitionService;

    @PostMapping("/create")
    @Operation(summary = "创建要货单", description = "单号由后端生成，状态固定落草稿")
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:create')")
    public CommonResult<Long> createRequisition(@Valid @RequestBody PurchaseRequisitionSaveReqVO createReqVO) {
        return success(requisitionService.createRequisition(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改要货单", description = "仅草稿/已驳回可改，明细整体替换")
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:update')")
    public CommonResult<Boolean> updateRequisition(@Valid @RequestBody PurchaseRequisitionSaveReqVO updateReqVO) {
        requisitionService.updateRequisition(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除要货单", description = "仅草稿/已驳回可删")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:delete')")
    public CommonResult<Boolean> deleteRequisition(@RequestParam("id") Long id) {
        requisitionService.deleteRequisition(id);
        return success(true);
    }

    @PutMapping("/submit")
    @Operation(summary = "提交审批", description = "草稿/已驳回 → 待审批")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:submit')")
    public CommonResult<Boolean> submitRequisition(@RequestParam("id") Long id) {
        requisitionService.submitRequisition(id);
        return success(true);
    }

    @PutMapping("/approve")
    @Operation(summary = "审批通过", description = "待审批 → 已通过，opinion 为审批意见，可空")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:approve')")
    public CommonResult<Boolean> approveRequisition(@RequestParam("id") Long id,
                                                    @RequestParam(value = "opinion", required = false) String opinion) {
        requisitionService.approveRequisition(id, opinion);
        return success(true);
    }

    @PutMapping("/reject")
    @Operation(summary = "驳回", description = "待审批 → 已驳回，opinion 为驳回原因，必填")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:approve')")
    public CommonResult<Boolean> rejectRequisition(@RequestParam("id") Long id,
                                                   @RequestParam(value = "opinion", required = false) String opinion) {
        requisitionService.rejectRequisition(id, opinion);
        return success(true);
    }

    @PutMapping("/convert")
    @Operation(summary = "转采购单", description = "已通过 → 已转采购，生成一张采购单草稿并回写单号；返回采购单编号")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:convert')")
    public CommonResult<Long> convertToPurchaseOrder(@RequestParam("id") Long id) {
        return success(requisitionService.convertToPurchaseOrder(id));
    }

    @GetMapping("/get")
    @Operation(summary = "获得要货单详情", description = "含明细与审批留痕")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:query')")
    public CommonResult<PurchaseRequisitionRespVO> getRequisition(@RequestParam("id") Long id) {
        return success(requisitionService.getRequisition(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得要货单分页")
    @PreAuthorize("@ss.hasPermission('saas:purchase-requisition:query')")
    public CommonResult<PageResult<PurchaseRequisitionRespVO>> getRequisitionPage(
            @Valid PurchaseRequisitionPageReqVO pageReqVO) {
        return success(requisitionService.getRequisitionPage(pageReqVO));
    }

}
