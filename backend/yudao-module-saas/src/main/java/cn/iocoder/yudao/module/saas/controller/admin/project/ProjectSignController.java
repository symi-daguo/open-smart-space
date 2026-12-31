/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSummaryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSyncRespVO;
import cn.iocoder.yudao.module.saas.service.project.ProjectSignService;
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
 * 管理后台 - 项目签约
 *
 * 端点分组（都挂在 /saas/project 下，与施工接口同域，权限点独立）：
 *   发起签约   POST /saas/project/sign
 *   取消签约   PUT  /saas/project/sign/cancel?projectId=
 *   确认签约   PUT  /saas/project/sign/confirm?projectId=
 *   同步签约   POST /saas/project/sign/sync
 *   签约看板   GET  /saas/project/sign/summary
 *   模板下拉   GET  /saas/project/sign/templates
 *
 * 为什么单独一个 Controller 而不是塞进 ProjectController：
 *   那个类的端点数是 8，已经接近「一个文件讲一件事」的边界；签约是另一条链路
 *   （跨到合同域、有并发占位、有补偿同步），混进去之后读的人要同时装两套不变量。
 *   路径前缀相同，对前端来说仍然是同一个域。
 */
@Tag(name = "管理后台 - 项目签约")
@RestController
@RequestMapping("/saas/project")
@Validated
public class ProjectSignController {

    @Resource
    private ProjectSignService projectSignService;

    @PostMapping("/sign")
    @Operation(summary = "发起项目签约",
            description = "占位 → 按模板创建合同草稿 → 回写合同号；项目进入「签约中」。"
                    + "只有待开工 / 施工中的项目允许签约，已完工 / 已作废会明确拒绝")
    @PreAuthorize("@ss.hasPermission('saas:project:sign')")
    public CommonResult<ProjectSignRespVO> signProject(@Valid @RequestBody ProjectSignReqVO reqVO) {
        return success(projectSignService.signProject(reqVO));
    }

    @PutMapping("/sign/cancel")
    @Operation(summary = "取消项目签约",
            description = "仅「签约中」且合同未签署（草稿 / 待签署 / 已作废）时允许；只解绑，不代作废合同")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:sign-cancel')")
    public CommonResult<Boolean> cancelSign(@RequestParam("projectId") Long projectId) {
        projectSignService.cancelSign(projectId);
        return success(true);
    }

    @PutMapping("/sign/confirm")
    @Operation(summary = "确认项目签约",
            description = "合同签署成功后由前端调用：校验合同 status = 3 后把项目置为已签约并写签约时间")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:sign-confirm')")
    public CommonResult<Boolean> confirmSign(@RequestParam("projectId") Long projectId) {
        projectSignService.confirmSign(projectId);
        return success(true);
    }

    @PostMapping("/sign/sync")
    @Operation(summary = "同步项目签约状态",
            description = "扫「签约中」的项目逐条比对合同状态，已签署的补记为已签约；"
                    + "用于前端漏调 confirm（关页面 / 断网）后的补救，也可挂定时任务")
    @PreAuthorize("@ss.hasPermission('saas:project:sign-sync')")
    public CommonResult<ProjectSignSyncRespVO> syncSignStatus() {
        return success(projectSignService.syncSignStatus());
    }

    @GetMapping("/sign/summary")
    @Operation(summary = "获得签约看板",
            description = "已签约 / 未签约 / 签约中 / 本月签约数 / 签约总金额；"
                    + "金额取「已签署合同的方案成交额」之和，口径见 Mapper 注释")
    @PreAuthorize("@ss.hasPermission('saas:project:sign-summary')")
    public CommonResult<ProjectSignSummaryRespVO> getSignSummary() {
        return success(projectSignService.getSignSummary());
    }

    @GetMapping("/sign/templates")
    @Operation(summary = "获得可用的合同模板（启用中）",
            description = "签约弹窗第一步用；带字段定义，前端据此渲染第二步表单。"
                    + "单独开这个端点是为了不依赖合同模板的查询权限")
    @PreAuthorize("@ss.hasPermission('saas:project:sign')")
    public CommonResult<List<EleContractTemplateRespVO>> getSignTemplates() {
        return success(projectSignService.getSignTemplates());
    }

}
