/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardTrendRespVO;
import cn.iocoder.yudao.module.saas.service.iot.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.EnergyOverviewRespVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - IoT 数据看板
 *
 * 三个接口全是 GET、全是只读，没有任何写操作 —— 看板会被反复打开，
 * 里面如果夹一个「顺带同步一下」的动作，就等于拿现场 HA 的稳定性换页面新鲜度。
 *
 * 权限统一用一个 saas:iot:dashboard:view：
 * 看板里同时出现了项目、空间、实例、设备四种数据，拆成四个 query 权限的结果是
 * 「给老板配齐要勾 4 个，漏一个页面就缺一块」，而能看设备数的人本来就能看设备名。
 */
@Tag(name = "管理后台 - IoT 数据看板")
@RestController
@RequestMapping("/saas/iot/dashboard")
@Validated
public class DashboardController {

    @Resource
    private DashboardService dashboardService;

    @Resource
    private cn.iocoder.yudao.module.saas.service.iot.EnergyService energyService;

    @GetMapping("/overview")
    @Operation(summary = "获得全局总览",
            description = "一次返回 KPI、各项目设备数、设备类型分布、异常实例提醒。首屏只发这一个请求，避免串行等待")
    @PreAuthorize("@ss.hasPermission('saas:iot:dashboard:view')")
    public CommonResult<DashboardOverviewRespVO> getOverview() {
        return success(dashboardService.getOverview());
    }

    @GetMapping("/project")
    @Operation(summary = "获得单项目看板",
            description = "项目不存在或不属于当前租户时返回 project 为 null 的空结构，由前端展示空状态")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('saas:iot:dashboard:view')")
    public CommonResult<DashboardProjectRespVO> getProjectDashboard(
            @RequestParam("projectId") Long projectId) {
        return success(dashboardService.getProjectDashboard(projectId));
    }

    @GetMapping("/trend")
    @Operation(summary = "获得近 N 天设备增长趋势",
            description = "只提供每日新增与累计总量；历史在线率没有快照表，不返回也不编造")
    @Parameter(name = "days", description = "天数，默认 7，取值 1~90", example = "7")
    @PreAuthorize("@ss.hasPermission('saas:iot:dashboard:view')")
    public CommonResult<DashboardTrendRespVO> getTrend(
            @RequestParam(value = "days", required = false, defaultValue = "7") Integer days) {
        return success(dashboardService.getTrend(days));
    }

    @GetMapping("/energy")
    @Operation(summary = "获得用电安全总览",
            description = "从已同步的设备 state 提取功率/电量/电压/电流并聚合；"
                    + "同一电表被多个实例同步时按实体前缀去重，避免电量翻倍")
    @Parameter(name = "projectId", description = "项目编号，空则统计全部")
    @PreAuthorize("@ss.hasPermission('saas:iot:dashboard:view')")
    public CommonResult<EnergyOverviewRespVO> getEnergyOverview(
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(energyService.getOverview(projectId));
    }

}
