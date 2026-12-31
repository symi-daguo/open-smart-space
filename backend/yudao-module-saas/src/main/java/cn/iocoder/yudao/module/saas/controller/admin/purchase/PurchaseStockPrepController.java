/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepSaveReqVO;
import cn.iocoder.yudao.module.saas.service.purchase.PurchaseStockPrepService;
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
 * 备货单 Controller
 *
 * 「入库」单独一个端点、单独一个权限点：这是本模块里唯一会真实增加库存的动作，
 * 和「改单据」完全是两种风险等级，不能共用 saas:purchase-prep:update。
 */
@Tag(name = "管理后台 - 备货单")
@RestController
@RequestMapping("/saas/purchase/prep")
@Validated
public class PurchaseStockPrepController {

    @Resource
    private PurchaseStockPrepService prepService;

    @PostMapping("/create")
    @Operation(summary = "创建备货单", description = "单号由后端生成，状态固定落草稿")
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:create')")
    public CommonResult<Long> createPrep(@Valid @RequestBody PurchaseStockPrepSaveReqVO createReqVO) {
        return success(prepService.createPrep(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改备货单", description = "仅草稿可改，明细整体替换")
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:update')")
    public CommonResult<Boolean> updatePrep(@Valid @RequestBody PurchaseStockPrepSaveReqVO updateReqVO) {
        prepService.updatePrep(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除备货单", description = "仅草稿可删")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:delete')")
    public CommonResult<Boolean> deletePrep(@RequestParam("id") Long id) {
        prepService.deletePrep(id);
        return success(true);
    }

    @PutMapping("/start")
    @Operation(summary = "开始备货", description = "草稿 → 备货中")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:update')")
    public CommonResult<Boolean> startPrep(@RequestParam("id") Long id) {
        prepService.startPrep(id);
        return success(true);
    }

    @PutMapping("/instock")
    @Operation(summary = "备货入库", description = "备货中 → 已入库：按明细逐行写库存与流水，批次台账同步累加")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:instock')")
    public CommonResult<Boolean> instockPrep(@RequestParam("id") Long id) {
        prepService.instockPrep(id);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废备货单", description = "草稿/备货中 → 已作废；已入库不可作废")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:cancel')")
    public CommonResult<Boolean> cancelPrep(@RequestParam("id") Long id,
                                            @RequestParam(value = "reason", required = false) String reason) {
        prepService.cancelPrep(id, reason);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得备货单详情", description = "含明细")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:query')")
    public CommonResult<PurchaseStockPrepRespVO> getPrep(@RequestParam("id") Long id) {
        return success(prepService.getPrep(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得备货单分页")
    @PreAuthorize("@ss.hasPermission('saas:purchase-prep:query')")
    public CommonResult<PageResult<PurchaseStockPrepRespVO>> getPrepPage(
            @Valid PurchaseStockPrepPageReqVO pageReqVO) {
        return success(prepService.getPrepPage(pageReqVO));
    }

}
