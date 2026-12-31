/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.wanshifu;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.service.wanshifu.WanshifuDispatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 派工单 → 万师傅平台（需要登录，和回调接口不同）。
 *
 * <p>权限复用派工单的 {@code saas:project:dispatch:update}，不新增权限串——
 * 这些都是"改派工单状态"的动作，没必要再拆一套权限出来。
 *
 * <p>注意前缀：system_menu 里派工单的按钮权限是 {@code saas:project:dispatch:*}，
 * 以前这里写成 {@code saas:dispatch:update}（漏了 project:），
 * 结果除超管外所有角色提交/批量提交/关闭万师傅订单都是 403 —— 已在 0.3.121 修正。
 */
@Tag(name = "管理后台 - 万师傅派单")
@RestController
@RequestMapping("/saas/wanshifu/dispatch")
public class WanshifuDispatchController {

    @Resource
    private WanshifuDispatchService wanshifuDispatchService;

    @PostMapping("/{id}/submit")
    @Operation(summary = "把派工单提交到万师傅",
            description = "异步接口：返回成功只代表万师傅接收了，下单结果通过回调通知")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:update')")
    public CommonResult<JsonNode> submit(@PathVariable("id") Long id) {
        return success(wanshifuDispatchService.submitOrder(id));
    }

    @PostMapping("/batch-submit")
    @Operation(summary = "批量提交派单到万师傅",
            description = "逐条提交，单条失败不影响其他；返回每条的成败")
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:update')")
    public CommonResult<java.util.Map<Long, String>> batchSubmit(@RequestBody java.util.List<Long> dispatchIds) {
        return success(wanshifuDispatchService.submitBatch(dispatchIds));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "关闭万师傅订单", description = "已指派师傅或已托管费用的单，万师傅可能拒绝关单")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:update')")
    public CommonResult<JsonNode> cancel(@PathVariable("id") Long id,
                                         @RequestParam(value = "reason", required = false) String reason) {
        return success(wanshifuDispatchService.cancelOrder(id, reason == null ? "内部取消" : reason));
    }
}
