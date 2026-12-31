/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 数据看板 - 全局总览 Response VO
 *
 * 为什么四块数据塞一个接口而不是拆成 4 个：
 *   首页一打开就要 KPI + 柱图 + 环图 + 告警，拆开就是 4 个请求串行等，
 *   首屏白屏时间变成 4 倍；而且四个数都来自同一批表，分四次查反而更难保证
 *   「KPI 说 342 台，柱图加起来 340 台」这类口径不一致。
 */
@Schema(description = "管理后台 - 数据看板全局总览 Response VO")
@Data
public class DashboardOverviewRespVO {

    @Schema(description = "KPI 指标")
    private DashboardCommonVO.Kpi kpi;

    @Schema(description = "各项目统计，按设备数倒序")
    private List<DashboardCommonVO.ProjectStat> projectStats;

    @Schema(description = "设备类型分布，按数量倒序")
    private List<DashboardCommonVO.DomainStat> domainStats;

    @Schema(description = "异常实例提醒（status != 1），最多 10 条")
    private List<DashboardCommonVO.InstanceWarning> instanceWarnings;

}
