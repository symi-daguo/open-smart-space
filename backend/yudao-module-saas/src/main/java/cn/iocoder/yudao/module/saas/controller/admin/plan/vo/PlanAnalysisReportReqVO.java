/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 管理后台 - 方案专业分析报告 PDF 请求 VO
 *
 * <p>三段分析（照度 / WiFi / 回路）均可为空：未运行的小节在 PDF 里写固定提示。
 * 三段全空报 {@code REPORT_INVALID}；请求体序列化后超过 2MB 报 {@code REPORT_TOO_LARGE}。
 */
@Schema(description = "管理后台 - 方案专业分析报告 PDF Request VO")
@Data
public class PlanAnalysisReportReqVO {

    @Schema(description = "方案编号；非空时校验方案存在")
    private Long planId;

    @Schema(description = "方案名称")
    private String planName;

    @Schema(description = "楼层（户型图）名称")
    private String floorplanName;

    @Schema(description = "报告生成时间（前端传 ISO / 本地时间字符串，原样展示）")
    private String generatedAt;

    @Schema(description = "照度模拟结果；空表示未运行")
    private Illuminance illuminance;

    @Schema(description = "WiFi 覆盖率分析结果；空表示未运行")
    private Wifi wifi;

    @Schema(description = "自动回路规划结果；空表示未运行")
    private Circuits circuits;

    // ==================== 照度模拟 ====================

    @Data
    public static class Illuminance {
        @Schema(description = "面积（㎡）")
        private Double areaSqm;
        @Schema(description = "平均照度（lx）")
        private Double avgLx;
        private Double minLx;
        private Double maxLx;
        @Schema(description = "均匀度 U0 = 最小 / 平均")
        private Double u0;
        @Schema(description = "LPD（W/㎡）")
        private Double lpd;
        private Double standardLx;
        private Double standardU0;
        private Double lpdLimit;
        @Schema(description = "总负载（W）")
        private Double totalLoadW;
        @Schema(description = "达标格占比（0~1）")
        private Double compliantRatio;
        private Boolean pass;
        private String thresholdNote;
        private List<RoomStat> rooms;
    }

    @Data
    public static class RoomStat {
        private String roomName;
        private String roomTypeName;
        private Double areaSqm;
        private Double avgLx;
        private Double minLx;
        private Double maxLx;
        private Double u0;
        private Double lpd;
        private Double standardLx;
        private Double standardU0;
        private Double lpdLimit;
        private Double loadW;
        private Boolean pass;
        private List<String> issues;
    }

    // ==================== WiFi 覆盖率分析 ====================

    @Data
    public static class Wifi {
        private Double areaSqm;
        private Double avgDbm;
        private Double minDbm;
        private Double maxDbm;
        @Schema(description = "覆盖率（0~100）")
        private Double coveragePct;
        private Double goodPct;
        private Double thresholdDbm;
        private Double weakAreaSqm;
        private Integer currentApCount;
        private Integer recommendedApCount;
        private String apSuggestionReason;
        private List<Ap> aps;
        private List<WifiRoom> rooms;
        @Schema(description = "信道建议条目")
        private List<String> channelLines;
        @Schema(description = "弱区房间条目")
        private List<String> weakRooms;
    }

    @Data
    public static class Ap {
        private String name;
        @Schema(description = "频段：2.4 / 5")
        private String band;
        private Integer channel;
        private Integer recommendedChannel;
        private Double txPowerDbm;
    }

    @Data
    public static class WifiRoom {
        private String roomName;
        private Double areaSqm;
        private Double avgDbm;
        private Double minDbm;
        private Double coveragePct;
        private Boolean weak;
    }

    // ==================== 自动回路规划 ====================

    @Data
    public static class Circuits {
        private Double totalLoadW;
        private Double lightingLoadW;
        private Double socketLoadW;
        private Double acLoadW;
        private Integer circuitCount;
        private Integer overloadedCount;
        private Double derate;
        private List<CircuitRow> rows;
        @Schema(description = "跳过（非负载）设备条目")
        private List<String> skipped;
    }

    @Data
    public static class CircuitRow {
        private String code;
        private String name;
        private String typeName;
        private Integer breakerA;
        private Integer pointCount;
        private Double loadW;
        private Double capacityW;
        private Double usagePct;
        private Boolean overloaded;
        private List<String> issues;
    }
}
