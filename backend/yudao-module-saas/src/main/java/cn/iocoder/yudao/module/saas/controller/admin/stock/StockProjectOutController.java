/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnShipReqVO;
import cn.iocoder.yudao.module.saas.service.stock.StockProjectOutService;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 项目出货单 Controller（对应原平台 /stock/projectstock）
 *
 * 出货动作单独一个端点：它是最重的那个动作（逐行扣库存 + 成本快照 + SN 校验），
 * 和「改单据头」混在一起，出事时无从判断是改了单还是动了库存。
 */
@Tag(name = "管理后台 - 库存项目出货单")
@RestController
@RequestMapping("/saas/stock/project-out")
@Validated
public class StockProjectOutController {

    @Resource
    private StockProjectOutService stockProjectOutService;

    @PostMapping("/create")
    @Operation(summary = "创建项目出货单", description = "状态为草稿；成本价在出货那一刻才快照，草稿阶段为 0")
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:create')")
    public CommonResult<Long> createProjectOut(@Valid @RequestBody StockProjectOutSaveReqVO reqVO) {
        return success(stockProjectOutService.createProjectOut(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改项目出货单", description = "仅草稿可改，明细整单重写")
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:update')")
    public CommonResult<Boolean> updateProjectOut(@Valid @RequestBody StockProjectOutSaveReqVO reqVO) {
        stockProjectOutService.updateProjectOut(reqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目出货单分页")
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:query')")
    public CommonResult<PageResult<StockProjectOutRespVO>> getProjectOutPage(
            @Valid StockProjectOutPageReqVO pageReqVO) {
        return success(stockProjectOutService.getProjectOutPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目出货单详情", description = "含明细行、产品名、按施工阶段的成本汇总")
    @Parameter(name = "id", description = "出货单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:query')")
    public CommonResult<StockProjectOutRespVO> getProjectOut(@RequestParam("id") Long id) {
        return success(stockProjectOutService.getProjectOut(id));
    }

    @PutMapping("/submit")
    @Operation(summary = "提交项目出货单", description = "草稿 → 待出货")
    @Parameter(name = "id", description = "出货单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:submit')")
    public CommonResult<Boolean> submitProjectOut(@RequestParam("id") Long id) {
        stockProjectOutService.submitProjectOut(id);
        return success(true);
    }

    @PutMapping("/ship")
    @Operation(summary = "项目出货", description = "待出货 → 已出货；逐行扣库存，成本按出库瞬间的加权成本快照")
    @Parameter(name = "id", description = "出货单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:ship')")
    public CommonResult<Boolean> shipProjectOut(
            @RequestParam("id") Long id,
            @RequestBody(required = false) List<StockSnShipReqVO> snItems) {
        stockProjectOutService.shipProjectOut(id, snItems);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目出货单", description = "仅草稿可删；出货后只能靠业务单据冲销")
    @Parameter(name = "id", description = "出货单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:projectout:delete')")
    public CommonResult<Boolean> deleteProjectOut(@RequestParam("id") Long id) {
        stockProjectOutService.deleteProjectOut(id);
        return success(true);
    }

}
