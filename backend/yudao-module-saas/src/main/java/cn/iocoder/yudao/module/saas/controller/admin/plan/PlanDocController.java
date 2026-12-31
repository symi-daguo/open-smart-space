/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocPageImageSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.DocPageImageDO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocSaveReqVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanDocService;
import cn.iocoder.yudao.module.saas.service.plan.PlanDocTheme;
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
 * 方案交付册
 *
 * <p>「一套方案 = 一本册子」：封面 / 概览 / 需求 / 空间 / 场景 / 设备 / 户型 / 报价 / 交付，共 9 页。
 * 文案页可编辑，数据页（空间、场景、设备、户型）正文由服务端按当前点位与设备实时装配。
 */
@Tag(name = "管理后台 - 方案交付册")
@RestController
@RequestMapping("/saas/plan/doc")
@Validated
public class PlanDocController {

    @Resource
    private PlanDocService planDocService;

    @GetMapping("/get")
    @Operation(summary = "获取交付册",
            description = "还没有册子时自动生成一份初稿并落库；数据页内容按当前点位与设备实时装配")
    @Parameter(name = "planId", description = "方案编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanDocRespVO> get(@RequestParam("planId") Long planId) {
        return success(planDocService.getByPlanId(planId));
    }

    @PostMapping("/regenerate")
    @Operation(summary = "重新生成初稿",
            description = "方案大改后使用。会覆盖手改的文案，并把校对状态清零")
    @Parameter(name = "planId", description = "方案编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanDocRespVO> regenerate(@RequestParam("planId") Long planId) {
        return success(planDocService.regenerate(planId));
    }

    @PutMapping("/save")
    @Operation(summary = "保存册子",
            description = "只采用文案页的正文与要点；数据页只保留标题与启停，正文忽略")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> save(@Valid @RequestBody PlanDocSaveReqVO reqVO) {
        planDocService.save(reqVO);
        return success(true);
    }

    @PostMapping("/review")
    @Operation(summary = "标记已逐页校对",
            description = "标记只对当前版本有效；之后再改任何一页，校对状态自动失效")
    @Parameter(name = "planId", description = "方案编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> review(@RequestParam("planId") Long planId) {
        planDocService.review(planId);
        return success(true);
    }

    // ==================== 页型配图 ====================

    @GetMapping("/page-image/list")
    @Operation(summary = "页型配图列表",
            description = "按页型返回门店配的场景图；没有配的页型不返回，前端按「无图」排版")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<DocPageImageDO>> pageImageList() {
        return success(planDocService.listPageImages());
    }

    @PutMapping("/page-image/save")
    @Operation(summary = "保存页型配图",
            description = "同一个页型只保留一张图，重复保存即覆盖")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> savePageImage(@RequestBody @Valid PlanDocPageImageSaveReqVO reqVO) {
        planDocService.savePageImage(reqVO);
        return success(true);
    }

    @GetMapping("/themes")
    @Operation(summary = "视觉主题列表",
            description = "色值由服务端给，前端不写死；改主题不需要发版")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanDocTheme.Theme>> themes() {
        return success(PlanDocTheme.all());
    }
}
