/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnInboundReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnTraceRespVO;
import cn.iocoder.yudao.module.saas.service.stock.StockSnService;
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
 * SN 序列号台账 Controller
 *
 * 只有三个端点，其中 inbound 是「扫码入库」的唯一入口：
 * 管 SN 的产品不在这里扫码就入不了库，所以「入库必须录入等量 SN」是入口级约束，
 * 而不是事后校验 —— 事后校验挡不住已经进仓的货。
 */
@Tag(name = "管理后台 - 库存 SN 台账")
@RestController
@RequestMapping("/saas/stock/sn")
@Validated
public class StockSnController {

    @Resource
    private StockSnService stockSnService;

    @PostMapping("/inbound")
    @Operation(summary = "SN 扫码入库",
            description = "产品必须启用 SN 管理；SN 个数必须等于入库数量；同事务内入库存并写台账")
    @PreAuthorize("@ss.hasPermission('saas:stock:sn:inbound')")
    public CommonResult<Boolean> inbound(@Valid @RequestBody StockSnInboundReqVO reqVO) {
        stockSnService.inbound(reqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得 SN 台账分页")
    @PreAuthorize("@ss.hasPermission('saas:stock:sn:query')")
    public CommonResult<PageResult<StockSnRespVO>> getSnPage(@Valid StockSnPageReqVO pageReqVO) {
        return success(stockSnService.getSnPage(pageReqVO));
    }

    @GetMapping("/trace")
    @Operation(summary = "SN 追溯", description = "给一个 SN 码，返回它的台账与完整流转（入库 → 出库 → 客户/项目）")
    @Parameter(name = "snCode", description = "SN 码", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:sn:query')")
    public CommonResult<StockSnTraceRespVO> trace(@RequestParam("snCode") String snCode) {
        return success(stockSnService.trace(snCode));
    }

}
