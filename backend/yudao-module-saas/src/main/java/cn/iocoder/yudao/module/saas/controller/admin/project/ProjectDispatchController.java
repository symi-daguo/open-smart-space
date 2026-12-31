/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchAssignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchSaveReqVO;
import cn.iocoder.yudao.module.saas.service.project.ProjectDispatchService;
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

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 项目派工单
 *
 * 路由前缀 /saas/project/dispatch，与 IoT 场景联动的 /saas/iot/dispatch 不冲突。
 *
 * 状态动作各一个端点：派单（写派单人/时间）→ 开工（打点实际开工日）→ 完工（打点实际完工日）
 * → 结算（冻结工费）。合并成一个 update-status 会让「谁派的、哪天开的工」这些
 * 追责字段无处落库。
 */
@Tag(name = "管理后台 - 项目派工单")
@RestController
@RequestMapping("/saas/project/dispatch")
@Validated
public class ProjectDispatchController {

    @Resource
    private ProjectDispatchService dispatchService;

    @PostMapping("/create")
    @Operation(summary = "创建派工单", description = "同一项目同一阶段只能有一张未作废派工单")
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:create')")
    public CommonResult<Long> createDispatch(@Valid @RequestBody ProjectDispatchSaveReqVO createReqVO) {
        return success(dispatchService.createDispatch(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改派工单", description = "改项目/阶段会重新做一次阶段占用校验")
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:update')")
    public CommonResult<Boolean> updateDispatch(@Valid @RequestBody ProjectDispatchSaveReqVO updateReqVO) {
        dispatchService.updateDispatch(updateReqVO);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得派工单分页", description = "带项目名称、派单人、施工人员姓名")
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:query')")
    public CommonResult<PageResult<ProjectDispatchRespVO>> getDispatchPage(
            @Valid ProjectDispatchPageReqVO pageReqVO) {
        return success(dispatchService.getDispatchPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得派工单详情")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:query')")
    public CommonResult<ProjectDispatchRespVO> getDispatch(@RequestParam("id") Long id) {
        return success(dispatchService.getDispatch(id));
    }

    @PutMapping("/assign")
    @Operation(summary = "派单", description = "待派单 → 已派单；内部员工给 userId，外部师傅给姓名+电话")
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:assign')")
    public CommonResult<Boolean> assignDispatch(@Valid @RequestBody ProjectDispatchAssignReqVO reqVO) {
        dispatchService.assignDispatch(reqVO);
        return success(true);
    }

    @PutMapping("/update-fee")
    @Operation(summary = "调整工费", description = "已结算不可改；其余未作废状态可改")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @Parameter(name = "laborFee", description = "工费金额", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:assign')")
    public CommonResult<Boolean> changeLaborFee(@RequestParam("id") Long id,
                                                @RequestParam("laborFee") BigDecimal laborFee) {
        dispatchService.changeLaborFee(id, laborFee);
        return success(true);
    }

    @PutMapping("/start")
    @Operation(summary = "开工", description = "已派单 → 施工中，补实际开工日")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:execute')")
    public CommonResult<Boolean> startDispatch(@RequestParam("id") Long id) {
        dispatchService.startDispatch(id);
        return success(true);
    }

    @PutMapping("/finish")
    @Operation(summary = "报完工", description = "施工中 → 已完工，补实际完工日")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:execute')")
    public CommonResult<Boolean> finishDispatch(@RequestParam("id") Long id) {
        dispatchService.finishDispatch(id);
        return success(true);
    }

    @PutMapping("/settle")
    @Operation(summary = "结算", description = "已完工 → 已结算；结算后工费冻结")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:settle')")
    public CommonResult<Boolean> settleDispatch(@RequestParam("id") Long id,
                                                @RequestParam(value = "remark", required = false) String remark) {
        dispatchService.settleDispatch(id, remark);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废派工单", description = "待派单/已派单/施工中 → 已作废；已完工/已结算不可作废")
    @Parameter(name = "id", description = "派工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:dispatch:cancel')")
    public CommonResult<Boolean> cancelDispatch(@RequestParam("id") Long id,
                                                @RequestParam(value = "reason", required = false) String reason) {
        dispatchService.cancelDispatch(id, reason);
        return success(true);
    }

}
