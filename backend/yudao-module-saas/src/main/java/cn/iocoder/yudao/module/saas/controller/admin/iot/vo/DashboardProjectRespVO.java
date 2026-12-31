/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 数据看板 - 单项目 Response VO
 *
 * 项目不存在 / 不属于当前租户时的约定：
 *   不抛异常，直接返回 project = null + 空列表 + 0 值的结构，
 *   前端看到 project 为空就渲染「项目不存在或无权访问」的空状态。
 *   理由：这个接口是被下拉框选出来的，正常路径下 id 一定存在；
 *   id 不存在只可能是手工改 URL 或越权访问，用 200 + 空结构让页面不炸，
 *   比抛一个语义对不上的 SPACE_NOT_EXISTS（"空间不存在"）更不容易误导排查。
 *   只有 projectId 传空时才抛 DASHBOARD_PROJECT_REQUIRED（那是调用方写错了）。
 */
@Schema(description = "管理后台 - 数据看板单项目 Response VO")
@Data
public class DashboardProjectRespVO {

    @Schema(description = "项目基本信息；项目不存在或不属于当前租户时为 null")
    private ProjectBrief project;

    @Schema(description = "KPI 指标")
    private DashboardCommonVO.Kpi kpi;

    @Schema(description = "空间统计，按空间树 path 排序（父在前、子在后）")
    private List<DashboardCommonVO.SpaceStat> spaceStats;

    @Schema(description = "设备类型分布，按数量倒序")
    private List<DashboardCommonVO.DomainStat> domainStats;

    @Schema(description = "离线设备列表（available = false），最多 20 条")
    private List<DashboardCommonVO.DeviceWarning> deviceWarnings;

    @Schema(description = "项目基本信息（只取看板用得到的字段，不吐整个 ProjectDO）")
    @Data
    public static class ProjectBrief {

        @Schema(description = "项目编号", example = "1")
        private Long id;

        @Schema(description = "项目名称", example = "示例体验店")
        private String name;

        @Schema(description = "项目编号（业务编号）", example = "XM202610280001")
        private String projectNo;

        @Schema(description = "施工地址", example = "示例地址")
        private String address;

        @Schema(description = "状态：1 待开工 2 施工中 3 已完成 4 已作废", example = "2")
        private Integer status;
    }

}
