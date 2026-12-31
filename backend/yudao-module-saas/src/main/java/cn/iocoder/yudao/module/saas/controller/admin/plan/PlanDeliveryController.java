/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDeliveryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanDeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 方案交付概览
 *
 * <p>两个页面共用这一个接口：
 * <ul>
 *   <li>方案清单（卡片视图）—— 每套方案走到哪一步、还差什么</li>
 *   <li>户型图与点位 —— 哪些方案传了图、布了几个点，点进去接着改</li>
 * </ul>
 *
 * <p>为什么不各写一个：两处要的数字完全一致，只是卡片排版不同。
 * 各写一套 SQL，加一个维度就要改两处，第二处一定会忘。
 */
@Tag(name = "管理后台 - 方案交付概览")
@RestController
@RequestMapping("/saas/plan/delivery")
@Validated
public class PlanDeliveryController {

    @Resource
    private PlanDeliveryService planDeliveryService;

    @GetMapping("/page")
    @Operation(summary = "方案交付概览分页",
            description = "按交付进度列出方案：户型图、房间、点位、设备绑定、分享链接。"
                    + "stage 把五个计数压成一个阶段（0 待传图 / 1 已传图 / 2 已布点 / 3 已绑设备 / 4 已分享）")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PageResult<PlanDeliveryRespVO>> getDeliveryPage(@Valid PlanPageReqVO reqVO) {
        return success(planDeliveryService.getDeliveryPage(reqVO));
    }
}
