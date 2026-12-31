/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import cn.iocoder.yudao.module.saas.service.stats.AftersaleStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 售后统计
 *
 * 六个接口全是 GET、全是只读，权限统一用 saas:stats:query（与其它统计页一致）：
 * 一个售后统计页里同时出现工单、客户、师傅三种数据，拆成三个权限的结果是
 * 「给店长配齐要勾三次，漏一个页面就缺一块」。
 *
 * 为什么不再加一个「一次性返回全部」的聚合接口：拆成 6 个端点后，
 * 前端可以先用 KPI 出首屏、再并行拉其余 5 块；单个聚合接口里任何一块 SQL 失败，
 * 整页都会白。前端用 Promise.all 把 6 个请求合并成一次等待（见 api/saas/stats）。
 */
@Tag(name = "管理后台 - 售后统计")
@RestController
@RequestMapping("/saas/stats/aftersale")
@Validated
public class AftersaleStatsController {

    @Resource
    private AftersaleStatsService aftersaleStatsService;

    @GetMapping("/kpi")
    @Operation(summary = "获得售后 KPI",
            description = "工单总数 / 待处理 / 处理中 / 已完成按建单时间落在区间内统计；"
                    + "超时未处理是当前时点数（建单超过 72 小时仍未完成），不受日期区间限制")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsAftersaleRespVO.Kpi> getKpi(@Valid StatsAftersaleReqVO reqVO) {
        return success(aftersaleStatsService.getKpi(reqVO));
    }

    @GetMapping("/trend")
    @Operation(summary = "获得售后趋势",
            description = "近 30 天（以筛选结束日期为锚点）每日新建 / 完工双线，缺天补 0")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsAftersaleRespVO.Trend> getTrend(@Valid StatsAftersaleReqVO reqVO) {
        return success(aftersaleStatsService.getTrend(reqVO));
    }

    @GetMapping("/by-type")
    @Operation(summary = "获得售后类型分布", description = "按 crm_aftersale_type 分组，类型被删/停用时显示「未选类型」")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<StatsCommonVO.CodeCount>> getTypeDistribution(@Valid StatsAftersaleReqVO reqVO) {
        return success(aftersaleStatsService.getTypeDistribution(reqVO));
    }

    @GetMapping("/by-source")
    @Operation(summary = "获得售后来源分布", description = "1 客户报修 2 内部创建 3 项目转售后")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<StatsCommonVO.CodeCount>> getSourceDistribution(@Valid StatsAftersaleReqVO reqVO) {
        return success(aftersaleStatsService.getSourceDistribution(reqVO));
    }

    @GetMapping("/worker-rank")
    @Operation(summary = "获得售后师傅排行",
            description = "处理工单数 TOP 10，带平均处理时长（接单 → 完工，只算已完工的单）")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<StatsAftersaleRespVO.Worker>> getWorkerRank(@Valid StatsAftersaleReqVO reqVO) {
        return success(aftersaleStatsService.getWorkerRank(reqVO));
    }

    @GetMapping("/overdue")
    @Operation(summary = "获得售后超时清单",
            description = "建单超过 72 小时仍未完成的工单，按建单时间升序，最多 50 条；不受日期区间限制")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<StatsAftersaleRespVO.OverdueTicket>> getOverdueList(@Valid StatsAftersaleReqVO reqVO) {
        return success(aftersaleStatsService.getOverdueList(reqVO));
    }

}
