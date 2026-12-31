/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnShipReqVO;
import cn.iocoder.yudao.module.saas.service.stock.StockSaleService;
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
 * 销售单 Controller
 *
 * 每个状态动作一个端点、一个权限点，不做成 update?id=&status=：
 *   - 提交（业务员/店长）与出库（仓管）本来就是两个人，合并后权限没法按动作收紧；
 *   - 出库不只是改状态，还要逐行写库存并校验 SN，混在通用更新里最容易漏。
 */
@Tag(name = "管理后台 - 库存销售单")
@RestController
@RequestMapping("/saas/stock/sale")
@Validated
public class StockSaleOrderController {

    @Resource
    private StockSaleService stockSaleService;

    @PostMapping("/create")
    @Operation(summary = "创建销售单", description = "状态为草稿；金额（合计/实收）由服务端按明细算出")
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:create')")
    public CommonResult<Long> createSaleOrder(@Valid @RequestBody StockSaleOrderSaveReqVO reqVO) {
        return success(stockSaleService.createSaleOrder(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改销售单", description = "仅草稿可改，明细整单重写")
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:update')")
    public CommonResult<Boolean> updateSaleOrder(@Valid @RequestBody StockSaleOrderSaveReqVO reqVO) {
        stockSaleService.updateSaleOrder(reqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得销售单分页")
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:query')")
    public CommonResult<PageResult<StockSaleOrderRespVO>> getSaleOrderPage(
            @Valid StockSaleOrderPageReqVO pageReqVO) {
        return success(stockSaleService.getSaleOrderPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得销售单详情", description = "含明细行、产品名，以及该行已出库的 SN 码")
    @Parameter(name = "id", description = "销售单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:query')")
    public CommonResult<StockSaleOrderRespVO> getSaleOrder(@RequestParam("id") Long id) {
        return success(stockSaleService.getSaleOrder(id));
    }

    @PutMapping("/submit")
    @Operation(summary = "提交销售单", description = "草稿 → 待出库")
    @Parameter(name = "id", description = "销售单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:submit')")
    public CommonResult<Boolean> submitSaleOrder(@RequestParam("id") Long id) {
        stockSaleService.submitSaleOrder(id);
        return success(true);
    }

    @PutMapping("/ship")
    @Operation(summary = "销售单出库", description = "待出库 → 已出库；逐行扣库存，库存不足整单回滚并指明是哪一行")
    @Parameter(name = "id", description = "销售单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:ship')")
    public CommonResult<Boolean> shipSaleOrder(
            @RequestParam("id") Long id,
            @RequestBody(required = false) List<StockSnShipReqVO> snItems) {
        stockSaleService.shipSaleOrder(id, snItems);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废销售单", description = "草稿/待出库 → 已作废；已出库不可作废。reason 为作废原因，可空")
    @Parameter(name = "id", description = "销售单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:sale:cancel')")
    public CommonResult<Boolean> cancelSaleOrder(@RequestParam("id") Long id,
                                                 @RequestParam(value = "reason", required = false) String reason) {
        stockSaleService.cancelSaleOrder(id, reason);
        return success(true);
    }

}
