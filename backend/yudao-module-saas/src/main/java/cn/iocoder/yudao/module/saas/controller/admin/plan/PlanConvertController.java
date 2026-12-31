/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConvertPreviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConvertReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConvertRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanStockCheckRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.service.plan.PlanConvertService;
import cn.iocoder.yudao.module.saas.service.plan.PlanStockCheckService;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 方案一键下单
 *
 * 权限拆两个点：
 *   saas:plan:query   → 预览 / 缺货预警 / 项目候选（只是看）
 *   saas:plan:convert → 真正生成单据（会占用单据号、影响库存与应收）
 *
 * 为什么不复用 saas:stock:sale:create：那个权限是「手工开一张销售单」，
 * 而这里一次操作会把整份方案的几十个点位变成单据，影响面完全不同，
 * 应该能单独授给店长、不给业务员。
 */
@Tag(name = "管理后台 - 方案一键下单")
@RestController
@RequestMapping("/saas/plan/convert")
@Validated
public class PlanConvertController {

    @Resource
    private PlanConvertService planConvertService;
    @Resource
    private PlanStockCheckService planStockCheckService;

    @GetMapping("/preview")
    @Operation(summary = "下单预览",
            description = "方案头（含已生成的单号）+ 按房间分组的点位 + 每个产品的库存与缺口，向导第 1/2 步用")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanConvertPreviewRespVO> preview(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId,
            @Parameter(description = "统计库存用的仓库，空表示全部仓库") @RequestParam(value = "warehouseId", required = false)
            Long warehouseId) {
        return success(planStockCheckService.preview(planId, warehouseId));
    }

    @GetMapping("/stock-check")
    @Operation(summary = "缺货预警",
            description = "按产品聚合的需求 / 现有库存 / 缺口。不锁库存，仅用于下单前的决策提示")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanStockCheckRespVO> stockCheck(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId,
            @Parameter(description = "仓库编号，空表示全部仓库合计") @RequestParam(value = "warehouseId", required = false)
            Long warehouseId) {
        return success(planStockCheckService.stockCheck(planId, warehouseId));
    }

    @GetMapping("/project-candidates")
    @Operation(summary = "可绑定的项目候选",
            description = "优先返回方案已关联的项目，再补同客户的项目。方案未关联项目时让用户从中选一个")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<ProjectDO>> projectCandidates(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId) {
        return success(planConvertService.projectCandidates(planId));
    }

    @PostMapping("/sale-order")
    @Operation(summary = "方案转销售单",
            description = "幂等：同一方案只会生成一张销售单，重复提交返回已生成的单号。"
                    + "单价 = 方案折后价，最低零售价校验沿用销售单自身的规则")
    @PreAuthorize("@ss.hasPermission('saas:plan:convert')")
    public CommonResult<PlanConvertRespVO> convertToSaleOrder(@Valid @RequestBody PlanConvertReqVO reqVO) {
        return success(planConvertService.convertToSaleOrder(reqVO));
    }

    @PostMapping("/project-out")
    @Operation(summary = "方案转项目出货单",
            description = "需绑定项目：不传 projectId 时取方案已关联的项目，方案未关联则报错让用户先选")
    @PreAuthorize("@ss.hasPermission('saas:plan:convert')")
    public CommonResult<PlanConvertRespVO> convertToProjectOut(@Valid @RequestBody PlanConvertReqVO reqVO) {
        return success(planConvertService.convertToProjectOut(reqVO));
    }

}
