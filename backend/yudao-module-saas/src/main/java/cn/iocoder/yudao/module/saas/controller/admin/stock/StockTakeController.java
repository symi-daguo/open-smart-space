/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeQtySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeSaveReqVO;
import cn.iocoder.yudao.module.saas.service.stock.StockTakeService;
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
 * 库存盘点 Controller
 *
 * 每个状态动作一个端点、一个权限点，不做成 update?id=&status=：
 *   - 提交审核（仓管员）与审核（店长/财务）本来是两个人，
 *     合并成一个「改状态」接口，权限就没法按动作收紧；
 *   - 审核不只是改状态，还要按差异写库存，混在通用更新里最容易漏掉。
 */
@Tag(name = "管理后台 - 库存盘点")
@RestController
@RequestMapping("/saas/stock/take")
@Validated
public class StockTakeController {

    @Resource
    private StockTakeService stockTakeService;

    @PostMapping("/create")
    @Operation(summary = "创建盘点单", description = "按仓库当前余额生成盘点明细；productIds 为空表示全盘")
    @PreAuthorize("@ss.hasPermission('saas:stock:take:create')")
    public CommonResult<Long> createTake(@Valid @RequestBody StockTakeSaveReqVO createReqVO) {
        return success(stockTakeService.createTake(createReqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "获得盘点单分页")
    @PreAuthorize("@ss.hasPermission('saas:stock:take:query')")
    public CommonResult<PageResult<StockTakeRespVO>> getTakePage(@Valid StockTakePageReqVO pageReqVO) {
        return success(stockTakeService.getTakePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得盘点单详情", description = "含明细行，以及每个产品的名称/型号/单位")
    @Parameter(name = "id", description = "盘点单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:take:query')")
    public CommonResult<StockTakeRespVO> getTake(@RequestParam("id") Long id) {
        return success(stockTakeService.getTake(id));
    }

    @PutMapping("/update-items")
    @Operation(summary = "录入实盘数量", description = "批量提交改动过的行，服务端重算差异与合计；草稿会自动进入盘点中")
    @PreAuthorize("@ss.hasPermission('saas:stock:take:update')")
    public CommonResult<Boolean> saveActualQty(@Valid @RequestBody StockTakeQtySaveReqVO reqVO) {
        stockTakeService.saveActualQty(reqVO);
        return success(true);
    }

    @PutMapping("/submit")
    @Operation(summary = "提交审核", description = "盘点中 → 待审核；存在未录入实盘数的行会被拒绝")
    @Parameter(name = "id", description = "盘点单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:take:submit')")
    public CommonResult<Boolean> submitTake(@RequestParam("id") Long id) {
        stockTakeService.submitTake(id);
        return success(true);
    }

    @PutMapping("/approve")
    @Operation(summary = "审核盘点单", description = "待审核 → 已审核，按差异逐行走库存变更并生成盘盈/盘亏流水；auditRemark 为审核意见，可空")
    @Parameter(name = "id", description = "盘点单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:take:audit')")
    public CommonResult<Boolean> approveTake(@RequestParam("id") Long id,
                                             @RequestParam(value = "auditRemark", required = false) String auditRemark) {
        stockTakeService.approveTake(id, auditRemark);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废盘点单", description = "草稿/盘点中/待审核 → 已作废；已审核不可作废。reason 为作废原因，可空")
    @Parameter(name = "id", description = "盘点单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:take:cancel')")
    public CommonResult<Boolean> cancelTake(@RequestParam("id") Long id,
                                            @RequestParam(value = "reason", required = false) String reason) {
        stockTakeService.cancelTake(id, reason);
        return success(true);
    }

}
