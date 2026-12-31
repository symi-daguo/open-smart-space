/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCopyReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCostPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCostRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPreviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import cn.iocoder.yudao.module.saas.service.plan.PlanTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 方案与报价")
@RestController
@RequestMapping("/saas/plan")
@Validated
public class PlanController {

    @Resource
    private PlanService planService;

    @Resource
    private PlanTemplateService planTemplateService;

    @PostMapping("/create")
    @Operation(summary = "创建方案")
    @PreAuthorize("@ss.hasPermission('saas:plan:create')")
    public CommonResult<Long> createPlan(@Valid @RequestBody PlanSaveReqVO createReqVO) {
        return success(planService.createPlan(createReqVO));
    }

    @PostMapping("/copy")
    @Operation(summary = "另存为新方案", description = "复制历史方案的房间与产品清单为新方案，按当前产品价重新算价；不继承户型图与点位坐标")
    @PreAuthorize("@ss.hasPermission('saas:plan:create')")
    public CommonResult<Long> copyPlan(@Valid @RequestBody PlanCopyReqVO reqVO) {
        return success(planTemplateService.copyPlan(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改方案")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> updatePlan(@Valid @RequestBody PlanSaveReqVO updateReqVO) {
        planService.updatePlan(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除方案")
    @PreAuthorize("@ss.hasPermission('saas:plan:delete')")
    public CommonResult<Boolean> deletePlan(@RequestParam("id") Long id) {
        planService.deletePlan(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除方案")
    @PreAuthorize("@ss.hasPermission('saas:plan:delete')")
    public CommonResult<Boolean> deletePlanList(@RequestParam("ids") List<Long> ids) {
        planService.deletePlanList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得方案详情", description = "含房间、明细与产品信息")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanRespVO> getPlan(@RequestParam("id") Long id) {
        return success(planService.getPlanDetail(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得方案分页")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PageResult<PlanRespVO>> getPlanPage(@Valid PlanPageReqVO pageReqVO) {
        PageResult<PlanDO> page = planService.getPlanPage(pageReqVO);
        PageResult<PlanRespVO> voPage = BeanUtils.toBean(page, PlanRespVO.class);
        // 列表要显示客户名，批量补一次
        planService.enrichCustomer(page.getList(), voPage.getList());
        return success(voPage);
    }

    @PostMapping("/preview")
    @Operation(summary = "算价预览", description = "不落库，供前端调折扣时实时看金额")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanPreviewRespVO> preview(@Valid @RequestBody PlanSaveReqVO reqVO) {
        return success(planService.preview(reqVO));
    }

    @GetMapping("/cost")
    @Operation(summary = "方案成本核算", description = "实收 / 成本 / 毛利 / 毛利率 + 明细（含赠品成本与未维护成本价标记）")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanCostRespVO> getPlanCost(@RequestParam("id") Long id) {
        return success(planService.getPlanCost(id));
    }

    @GetMapping("/cost/page")
    @Operation(summary = "方案成本分页",
            description = "批量看毛利，成本合计由一条 SQL 聚合。返回里带 status，"
                    + "做「已签约」口径的统计时请自行过滤 status >= 3 —— 草稿方案的金额是报价不是成交。")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PageResult<PlanCostRespVO>> getPlanCostPage(@Valid PlanCostPageReqVO reqVO) {
        return success(planService.getPlanCostPage(reqVO));
    }
}
