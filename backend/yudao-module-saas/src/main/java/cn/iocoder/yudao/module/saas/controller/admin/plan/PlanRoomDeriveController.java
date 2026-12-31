/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRoomRederiveRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanDesignerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 方案房间轮廓重算
 *
 * <p>只服务一件事：把「导入时用最近两条墙线夹矩形」那个错误算法落库的历史房间，
 * 按已存档的设计器 JSON（plan_floorplan.designer_json）重算成真正的墙图围合多边形。
 *
 * <p>权限点复用 saas:plan:update（与 PlanDesignerController 的写接口一致），
 * 不新造 saas:plan:designer:* —— 菜单里没有对应按钮行，权限串会立刻对不上。
 *
 * <p>幂等：同一份 designer_json 反复调用，写回的顶点与面积完全一致。
 */
@Tag(name = "管理后台 - 方案房间轮廓重算")
@RestController
@RequestMapping("/saas/plan/designer/rooms")
@Validated
public class PlanRoomDeriveController {

    @Resource
    private PlanDesignerService planDesignerService;

    @PostMapping("/rederive")
    @Operation(summary = "按墙图重算房间轮廓",
            description = "读 plan_floorplan.designer_json 的墙与房间标签点，用 JTS 求围合面并内缩半墙厚，"
                    + "覆盖写回 plan_room 的 polygon / area_sqm / shape_type / rect_*；"
                    + "推导不出的房间保留原值并在 fallback 里计数")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanRoomRederiveRespVO> rederiveRooms(@RequestParam("planId") Long planId) {
        return success(planDesignerService.rederiveRooms(planId));
    }
}
