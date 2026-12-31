/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanMaterialRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanMaterialSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanMaterialSummaryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PrdMaterialPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PrdMaterialSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PrdMaterialDO;
import cn.iocoder.yudao.module.saas.service.plan.PlanMaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 材料管理（材料库 + 方案材料明细）
 *
 * 两组接口放在一个 Controller：材料库是「有什么可选」，方案材料是「这个方案选了什么」，
 * 前端是同一个页面的两个 tab，分开两个 Controller 只会让权限串和路径对不上。
 *
 * 注意：材料金额**不进** plan_main.final_amount，用 /summary 单独取小计。
 */
@Tag(name = "管理后台 - 材料管理")
@RestController
@RequestMapping("/saas/plan/material")
@Validated
public class PlanMaterialController {

    @Resource
    private PlanMaterialService planMaterialService;

    // ==================== 材料库 ====================

    @GetMapping("/page")
    @Operation(summary = "获得材料库分页")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PageResult<PrdMaterialDO>> getMaterialPage(@Valid PrdMaterialPageReqVO reqVO) {
        return success(planMaterialService.getMaterialPage(reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得材料")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PrdMaterialDO> getMaterial(@RequestParam("id") Long id) {
        return success(planMaterialService.getMaterial(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增材料")
    @PreAuthorize("@ss.hasPermission('saas:plan:create')")
    public CommonResult<Long> createMaterial(@Valid @RequestBody PrdMaterialSaveReqVO reqVO) {
        return success(planMaterialService.createMaterial(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改材料")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> updateMaterial(@Valid @RequestBody PrdMaterialSaveReqVO reqVO) {
        planMaterialService.updateMaterial(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除材料", description = "已被方案引用时拒绝删除，请改用「停用」")
    @PreAuthorize("@ss.hasPermission('saas:plan:delete')")
    public CommonResult<Boolean> deleteMaterial(@RequestParam("id") Long id) {
        planMaterialService.deleteMaterial(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除材料")
    @PreAuthorize("@ss.hasPermission('saas:plan:delete')")
    public CommonResult<Boolean> deleteMaterialList(@RequestParam("ids") List<Long> ids) {
        planMaterialService.deleteMaterialList(ids);
        return success(true);
    }

    // ==================== 方案材料 ====================

    @GetMapping("/list-by-plan")
    @Operation(summary = "获得方案的材料清单", description = "带材料名称/型号/单位/规格/成本价")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanMaterialRespVO>> getListByPlan(@RequestParam("planId") Long planId) {
        return success(planMaterialService.getListByPlan(planId));
    }

    @PostMapping("/save-by-plan")
    @Operation(summary = "保存方案材料清单", description = "整单覆盖：先清空该方案的材料行，再按传入的清单插入；金额由服务端计算")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> saveByPlan(@Valid @RequestBody PlanMaterialSaveReqVO reqVO) {
        planMaterialService.saveByPlan(reqVO);
        return success(true);
    }

    @GetMapping("/summary")
    @Operation(summary = "方案材料小计",
            description = "供报价单参考。材料金额不计入 plan_main.final_amount，辅材单独算")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanMaterialSummaryRespVO> getSummary(@RequestParam("planId") Long planId) {
        return success(planMaterialService.getSummary(planId));
    }
}
