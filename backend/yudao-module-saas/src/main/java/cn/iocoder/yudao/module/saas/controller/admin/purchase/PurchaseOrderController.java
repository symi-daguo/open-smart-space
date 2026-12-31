/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.service.purchase.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 采购单")
@RestController
@RequestMapping("/saas/purchase/order")
@Validated
public class PurchaseOrderController {

    @Resource
    private PurchaseOrderService purchaseOrderService;

    @PostMapping("/create")
    @Operation(summary = "创建采购单", description = "单号由后端生成，状态固定落草稿，总额按明细重算")
    @PreAuthorize("@ss.hasPermission('saas:purchase-order:create')")
    public CommonResult<Long> createPurchaseOrder(@Valid @RequestBody PurchaseOrderSaveReqVO createReqVO) {
        return success(purchaseOrderService.createPurchaseOrder(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改采购单", description = "仅草稿/待审核可改，明细整体替换")
    @PreAuthorize("@ss.hasPermission('saas:purchase-order:update')")
    public CommonResult<Boolean> updatePurchaseOrder(@Valid @RequestBody PurchaseOrderSaveReqVO updateReqVO) {
        purchaseOrderService.updatePurchaseOrder(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除采购单", description = "仅草稿/待审核可删，明细物理删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-order:delete')")
    public CommonResult<Boolean> deletePurchaseOrder(@RequestParam("id") Long id) {
        purchaseOrderService.deletePurchaseOrder(id);
        return success(true);
    }

    /**
     * 状态流转统一走一个入口，合法与否由 Service 的状态机判断。
     *
     * 权限这里给的是「可对采购单状态动手」的并集：提交/审核/入库/取消各有一个权限点，
     * 前端按各自的权限点显示按钮，后端只保证「状态流转本身合法」。
     * 这样不会出现「有点提交按钮却没点审核按钮」的人误审批。
     */
    @PutMapping("/update-status")
    @Operation(summary = "更新采购单状态",
            description = "1 草稿 2 待审核 3 已审核 4 已入库 5 已取消，非法流转会被拒绝")
    @PreAuthorize("@ss.hasAnyPermissions('saas:purchase-order:update', 'saas:purchase-order:submit', "
            + "'saas:purchase-order:approve', 'saas:purchase-order:instock', 'saas:purchase-order:cancel')")
    public CommonResult<Boolean> updateOrderStatus(@RequestParam("id") Long id,
                                                   @RequestParam("status") Integer status) {
        purchaseOrderService.updateOrderStatus(id, status);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得采购单详情", description = "含供应商名与明细")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-order:query')")
    public CommonResult<PurchaseOrderRespVO> getPurchaseOrder(@RequestParam("id") Long id) {
        return success(purchaseOrderService.getPurchaseOrder(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得采购单分页")
    @PreAuthorize("@ss.hasPermission('saas:purchase-order:query')")
    public CommonResult<PageResult<PurchaseOrderRespVO>> getPurchaseOrderPage(@Valid PurchaseOrderPageReqVO pageReqVO) {
        return success(purchaseOrderService.getPurchaseOrderPage(pageReqVO));
    }

    @GetMapping("/statistics")
    @Operation(summary = "采购单统计", description = "按状态返回数量与金额，固定 5 行")
    @PreAuthorize("@ss.hasPermission('saas:purchase-order:statistics')")
    public CommonResult<List<Map<String, Object>>> getStatistics() {
        return success(purchaseOrderService.getOrderStatistics());
    }
}
