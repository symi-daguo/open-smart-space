/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.service.project.ProjectChangeOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 项目变更单
 *
 * 端点分组：
 *   单据 CRUD     /saas/project/change-order/{create,update,get,page}
 *   提交客户确认   POST /saas/project/change-order/submit
 *   客户确认/拒绝  POST /saas/project/change-order/confirm、/reject
 *   作废 / 删除    POST /saas/project/change-order/cancel、DELETE /delete
 *
 * 每个动作一个端点、一个权限点，不做成 update?id=&status=：
 *   确认/拒绝要写确认时间与备注留痕，作废与删除有状态前置校验，
 * 合并成一个「改状态」接口，留痕和校验很容易在后续改动里被漏掉。
 */
@Tag(name = "管理后台 - 项目变更单")
@RestController
@RequestMapping("/saas/project/change-order")
@Validated
public class ProjectChangeOrderController {

    @Resource
    private ProjectChangeOrderService changeOrderService;

    @PostMapping("/create")
    @Operation(summary = "创建变更单", description = "仅草稿态；项目必须存在且在当前账号数据范围内")
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:create')")
    public CommonResult<Long> createChangeOrder(@Valid @RequestBody ChangeOrderSaveReqVO createReqVO) {
        return success(changeOrderService.createChangeOrder(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改变更单", description = "仅草稿可改；提交客户确认后内容冻结")
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:update')")
    public CommonResult<Boolean> updateChangeOrder(@Valid @RequestBody ChangeOrderSaveReqVO updateReqVO) {
        changeOrderService.updateChangeOrder(updateReqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得变更单分页", description = "带项目名称、类型与状态文案")
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:query')")
    public CommonResult<PageResult<ChangeOrderRespVO>> getChangeOrderPage(
            @Valid ChangeOrderPageReqVO pageReqVO) {
        return success(changeOrderService.getChangeOrderPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得变更单详情", description = "含解析后的明细数组、确认时间与备注")
    @Parameter(name = "id", description = "变更单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:query')")
    public CommonResult<ChangeOrderRespVO> getChangeOrder(@RequestParam("id") Long id) {
        return success(changeOrderService.getChangeOrder(id));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交客户确认", description = "草稿 → 待客户确认；提交后内容不可再改")
    @Parameter(name = "id", description = "变更单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:update')")
    public CommonResult<Boolean> submitChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.submitChangeOrder(id);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "客户确认变更单", description = "待客户确认 → 已确认；记录确认时间与备注")
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:confirm')")
    public CommonResult<Boolean> confirmChangeOrder(@Valid @RequestBody ChangeOrderConfirmReqVO reqVO) {
        changeOrderService.confirmChangeOrder(reqVO);
        return success(true);
    }

    @PostMapping("/reject")
    @Operation(summary = "客户拒绝变更单", description = "待客户确认 → 已拒绝；记录拒绝时间与备注")
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:confirm')")
    public CommonResult<Boolean> rejectChangeOrder(@Valid @RequestBody ChangeOrderConfirmReqVO reqVO) {
        changeOrderService.rejectChangeOrder(reqVO);
        return success(true);
    }

    @PostMapping("/cancel")
    @Operation(summary = "作废变更单", description = "草稿 / 待客户确认 → 已取消；已确认 / 已拒绝为结论态不可作废")
    @Parameter(name = "id", description = "变更单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:cancel')")
    public CommonResult<Boolean> cancelChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.cancelChangeOrder(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除变更单", description = "仅草稿 / 已取消可逻辑删除；结论态单据保留可查")
    @Parameter(name = "id", description = "变更单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:change-order:delete')")
    public CommonResult<Boolean> deleteChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.deleteChangeOrder(id);
        return success(true);
    }

}
