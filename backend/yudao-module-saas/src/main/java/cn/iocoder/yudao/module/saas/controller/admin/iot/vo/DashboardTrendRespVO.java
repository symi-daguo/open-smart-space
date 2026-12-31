/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 数据看板 - 趋势 Response VO
 *
 * 只给「能算出来的趋势」，不给编出来的趋势：
 *   ① 每日新增设备数：iot_device.create_time 按天分组，真实数据；
 *   ② 设备总量：由 create_time 累计回推（窗口开始前的存量 + 每日新增），也是真实数据；
 *   ③ 在线率：**只有当前值**。库里没有按天的状态快照表，历史在线率无从算起，
 *      所以这里不返回 points[].onlineRate，避免前端画出条假曲线。
 */
@Schema(description = "管理后台 - 数据看板趋势 Response VO")
@Data
public class DashboardTrendRespVO {

    @Schema(description = "查询天数", example = "7")
    private Integer days;

    @Schema(description = "每日点位，按日期升序，缺数据的日期补 0")
    private List<TrendPoint> points;

    @Schema(description = "当前设备总数", example = "342")
    private Long currentDeviceCount;

    @Schema(description = "当前在线设备数", example = "87")
    private Long currentOnlineDeviceCount;

    @Schema(description = "当前在线率（百分比，保留 1 位小数）", example = "25.4")
    private Double currentOnlineRate;

    @Schema(description = "口径说明，前端直接展示给用户")
    private String note;

    @Schema(description = "一个点的趋势数据")
    @Data
    public static class TrendPoint {

        @Schema(description = "日期", example = "yyyy-MM-dd")
        private LocalDate statDate;

        @Schema(description = "当日新增设备数", example = "12")
        private Long newDeviceCount;

        @Schema(description = "当日结束时的设备总量（累计）", example = "330")
        private Long totalDeviceCount;
    }

    /**
     * Mapper 里的按天分组结果（内部用，不进 JSON）
     *
     * 单独一个类而不是直接让 TrendPoint 带 statDate + newCount：
     * totalDeviceCount 要由 Service 逐日累加出来，Mapper 只负责给「当日新增」，
     * 两个对象字段对不齐反而更容易看错。
     */
    @Schema(description = "按天新增设备数（内部用）", hidden = true)
    @Data
    public static class DailyNewDevice {

        @Schema(description = "统计日期")
        private LocalDate statDate;

        @Schema(description = "当日新增设备数")
        private Long newCount;
    }

}
