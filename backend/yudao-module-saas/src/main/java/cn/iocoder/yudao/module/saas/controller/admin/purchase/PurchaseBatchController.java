/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchFefoSuggestRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchOutboundReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchSaveReqVO;
import cn.iocoder.yudao.module.saas.service.purchase.StockBatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 批次管理 Controller
 *
 * 挂在采购路径下（/saas/purchase/batch）而不是库存路径下：
 * 批次是「采购进来的哪一批货」，入库时与采购/备货单据一起产生；
 * 库存模块只认 (仓库, 产品, 批次) 三件套，不需要知道批次的有效期与来源。
 */
@Tag(name = "管理后台 - 批次管理")
@RestController
@RequestMapping("/saas/purchase/batch")
@Validated
public class PurchaseBatchController {

    @Resource
    private StockBatchService stockBatchService;

    @PostMapping("/register")
    @Operation(summary = "登记批次", description = "stockInQty > 0 时同时真实入库（走 StockService.stockIn）")
    @PreAuthorize("@ss.hasPermission('saas:purchase-batch:create')")
    public CommonResult<Long> register(@Valid @RequestBody StockBatchSaveReqVO reqVO) {
        return success(stockBatchService.register(reqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "获得批次分页", description = "默认只列有货批次；按有效期升序，快过期的排前面")
    @PreAuthorize("@ss.hasPermission('saas:purchase-batch:query')")
    public CommonResult<PageResult<StockBatchRespVO>> getBatchPage(@Valid StockBatchPageReqVO pageReqVO) {
        return success(stockBatchService.getBatchPage(pageReqVO));
    }

    @GetMapping("/fefo-suggest")
    @Operation(summary = "FEFO 出库建议", description = "按有效期升序给出建议扣减清单，只算不写；人工调整后走 /outbound")
    @Parameter(name = "warehouseId", description = "仓库编号", required = true)
    @Parameter(name = "productId", description = "产品编号", required = true)
    @Parameter(name = "quantity", description = "本次要出库的数量", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-batch:query')")
    public CommonResult<StockBatchFefoSuggestRespVO> suggestFefo(@RequestParam("warehouseId") Long warehouseId,
                                                                 @RequestParam("productId") Long productId,
                                                                 @RequestParam("quantity") Integer quantity) {
        return success(stockBatchService.suggestFefo(warehouseId, productId, quantity));
    }

    @PostMapping("/outbound")
    @Operation(summary = "按批次出库", description = "逐批调 StockService.stockOut 并扣减批次台账，同一事务")
    @PreAuthorize("@ss.hasPermission('saas:purchase-batch:outbound')")
    public CommonResult<Boolean> outboundByBatch(@Valid @RequestBody StockBatchOutboundReqVO reqVO) {
        stockBatchService.outboundByBatch(reqVO);
        return success(true);
    }

    @GetMapping("/check-consistency")
    @Operation(summary = "批次与库存一致性校验",
            description = "逐产品比对「批次台账合计」与「库存余额合计」，只返回有差异的产品")
    @PreAuthorize("@ss.hasPermission('saas:purchase-batch:check')")
    public CommonResult<StockBatchCheckRespVO> checkConsistency() {
        return success(stockBatchService.checkConsistency());
    }

}
