/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateApplyReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 方案模板管理
 *
 * 权限点全部复用方案板块已有的 4 个（不新造 saas:plan:template:*）：
 * 新权限点意味着每个租户的自定义角色都要重新授权，没授到的角色点进去就是 403。
 * 语义上也说得通：另存为模板 / 套用模板都是「新建一个方案」，用 create 恰到好处。
 */
@Tag(name = "管理后台 - 方案模板")
@RestController
@RequestMapping("/saas/plan/template")
@Validated
public class PlanTemplateController {

    @Resource
    private PlanTemplateService planTemplateService;

    @GetMapping("/page")
    @Operation(summary = "获得方案模板分页", description = "只返回 is_template = 1 的方案，带房间数与产品数")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PageResult<PlanTemplateRespVO>> getTemplatePage(@Valid PlanPageReqVO reqVO) {
        return success(planTemplateService.getTemplatePage(reqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "另存为模板", description = "复制方案的主表/房间/明细，副本标记为模板；不复制户型图与点位坐标")
    @PreAuthorize("@ss.hasPermission('saas:plan:create')")
    public CommonResult<Long> createTemplate(@Valid @RequestBody PlanTemplateCreateReqVO reqVO) {
        return success(planTemplateService.saveAsTemplate(reqVO));
    }

    @PostMapping("/apply")
    @Operation(summary = "套用模板生成新方案",
            description = "按模板的房间与产品清单建新方案；设计器坐标不继承，金额按当前产品价重新计算")
    @PreAuthorize("@ss.hasPermission('saas:plan:create')")
    public CommonResult<Long> applyTemplate(@Valid @RequestBody PlanTemplateApplyReqVO reqVO) {
        return success(planTemplateService.applyTemplate(reqVO));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除方案模板", description = "模板本体 + 房间 + 明细 + 预置快照一起删除")
    @PreAuthorize("@ss.hasPermission('saas:plan:delete')")
    public CommonResult<Boolean> deleteTemplate(@RequestParam("id") Long id) {
        planTemplateService.deleteTemplate(id);
        return success(true);
    }
}
