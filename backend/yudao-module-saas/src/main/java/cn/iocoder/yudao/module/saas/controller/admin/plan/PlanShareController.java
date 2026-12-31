/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareActivityRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptHandleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptStatsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareActivityService;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareReceiptService;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 方案客户分享")
@RestController
@RequestMapping("/saas/plan/share")
@Validated
public class PlanShareController {

    @Resource
    private PlanShareService planShareService;
    @Resource
    private PlanShareReceiptService planShareReceiptService;
    @Resource
    private PlanShareActivityService planShareActivityService;

    @PostMapping("/create")
    @Operation(summary = "生成分享链接",
            description = "同一方案可生成多条（有效期互不影响）。演示模式下即使请求 allowDevice=true 也会被强制关掉")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanShareRespVO> create(@Valid @RequestBody PlanShareCreateReqVO reqVO) {
        return success(planShareService.create(reqVO));
    }

    @GetMapping("/list")
    @Operation(summary = "方案下的分享记录（含已撤销，便于追溯）")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanShareRespVO>> list(@RequestParam("planId") Long planId) {
        return success(planShareService.listByPlanId(planId));
    }

    @DeleteMapping("/revoke")
    @Operation(summary = "撤销分享", description = "链接立刻失效，记录保留可追溯")
    @Parameter(name = "id", description = "分享记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> revoke(@RequestParam("id") Long id) {
        planShareService.revoke(id);
        return success(true);
    }

    // ==================== 分享页回执（1.0.10） ====================

    @GetMapping("/receipt/list")
    @Operation(summary = "方案下的客户回执列表",
            description = "客户在分享页提交的确认 / 疑问 / 调整 / 预约回执，新的在前；按方案校验部门归属")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanShareReceiptRespVO>> receiptList(@RequestParam("planId") Long planId) {
        return success(planShareReceiptService.listByPlanId(planId));
    }

    @PutMapping("/receipt/handle")
    @Operation(summary = "处理客户回执", description = "标记已处理并记录处理备注；按所属方案校验部门归属")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> handleReceipt(@Valid @RequestBody PlanShareReceiptHandleReqVO reqVO) {
        return success(planShareReceiptService.handle(reqVO));
    }

    @GetMapping("/receipt/stats")
    @Operation(summary = "方案确认率与回执统计",
            description = "方案确认率 = 已确认方案数 ÷ 已分享方案数 × 100（C3 口径）；传 planId 看单方案，不传看当前账号数据范围全店")
    @Parameter(name = "planId", description = "方案编号（不传为全店口径）")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanShareReceiptStatsRespVO> receiptStats(
            @RequestParam(value = "planId", required = false) Long planId) {
        return success(planShareReceiptService.stats(planId));
    }

    // ==================== 分享活动时间线（1.0.12） ====================

    @GetMapping("/activity/list")
    @Operation(summary = "方案下的分享活动时间线",
            description = "打开 / 翻页 / 停留 / 回执 / 设备操作轨迹，新的在前；按方案校验部门归属，不返回来源 IP / UA")
    @Parameter(name = "planId", description = "方案编号（与 shareId 至少传一个）")
    @Parameter(name = "shareId", description = "分享记录编号（与 planId 至少传一个）")
    @Parameter(name = "limit", description = "条数上限（1..200，默认 200）")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanShareActivityRespVO>> activityList(
            @RequestParam(value = "planId", required = false) Long planId,
            @RequestParam(value = "shareId", required = false) Long shareId,
            @RequestParam(value = "limit", required = false) Integer limit) {
        return success(planShareActivityService.list(planId, shareId, limit));
    }
}
