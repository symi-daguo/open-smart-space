/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后统计 Response VO
 *
 * 六个接口的返回体收敛在一个文件里（同 StatsCommonVO 的做法）：
 * 每个都是 3~8 个字段的小结构，单独建 6 个文件只会变成 6 个只有 20 行的类。
 */
@Schema(description = "管理后台 - 售后统计")
public class StatsAftersaleRespVO {

    /**
     * KPI 五个数
     *
     * 口径（页面上必须显式写出来，不能让用户猜）：
     *   · total / pending / processing / finished —— 按「建单时间」落在所选区间内统计；
     *   · overdue —— **当前**仍未完成且超 SLA 的工单数，不受日期区间限制
     *     （这是「现在马上要处理」的清单，只按区间截取会漏掉上周就该处理的单）。
     */
    @Schema(description = "售后 KPI")
    @Data
    public static class Kpi {

        @Schema(description = "区间内新建工单总数（含已取消）", example = "128")
        private Long total = 0L;

        @Schema(description = "待处理 = 待派单(1) + 待接收(2)", example = "6")
        private Long pending = 0L;

        @Schema(description = "处理中 = 服务中(3)", example = "4")
        private Long processing = 0L;

        @Schema(description = "已完成 = 已完成(4) + 已关单(5)", example = "110")
        private Long finished = 0L;

        @Schema(description = "超时未处理：当前未完成且建单已超过 SLA 小时数，不受日期区间限制", example = "2")
        private Long overdue = 0L;

        @Schema(description = "SLA 小时数（工单表没有 SLA 列，用的是固定口径）", example = "72")
        private Integer slaHours = 72;

    }

    /** 趋势图上的一个点 */
    @Schema(description = "售后趋势点")
    @Data
    public static class TrendPoint {

        @Schema(description = "日期 yyyy-MM-dd", example = "yyyy-MM-dd")
        private String date;

        @Schema(description = "当日新建工单数", example = "5")
        private Long created = 0L;

        @Schema(description = "当日完成工单数（按完工时间归日）", example = "3")
        private Long finished = 0L;

    }

    /**
     * 师傅排行行
     *
     * avgHours 只统计「接单时间与完工时间都有值」的工单：
     * 还在服务中的单没有完工时间，把它们算进平均值会让处理时长凭空变短。
     * 一单都没完工时返回 null，前端显示「—」而不是 0。
     */
    @Schema(description = "售后师傅排行行")
    @Data
    public static class Worker {

        @Schema(description = "处理人编号", example = "1024")
        private Long userId;

        @Schema(description = "处理人昵称", example = "张师傅")
        private String userName;

        @Schema(description = "区间内处理（被派）工单数", example = "18")
        private Long cnt = 0L;

        @Schema(description = "其中已完工的单数", example = "15")
        private Long finishedCnt = 0L;

        @Schema(description = "平均处理时长（小时，接单 → 完工），一单未完工时为 null", example = "6.5")
        private BigDecimal avgHours;

    }

    /** 超时工单行 */
    @Schema(description = "售后超时工单")
    @Data
    public static class OverdueTicket {

        @Schema(description = "工单编号", example = "1873000000000000001")
        private Long id;

        @Schema(description = "工单号", example = "AS202610290001")
        private String ticketNo;

        @Schema(description = "客户名称", example = "大锅小区 3-1801")
        private String customerName;

        @Schema(description = "售后类型", example = "不制冷")
        private String typeName;

        @Schema(description = "处理人编号（可能为空：还没派单）")
        private Long assignUserId;

        @Schema(description = "处理人昵称（可能为空）", example = "张师傅")
        private String assignUserName;

        @Schema(description = "状态：1 待派单 2 待接收 3 服务中", example = "1")
        private Integer status;

        @Schema(description = "紧急程度：1 普通 2 紧急", example = "2")
        private Integer urgency;

        @Schema(description = "建单时间")
        private LocalDateTime createTime;

        @Schema(description = "已超时时长（小时）", example = "128")
        private Long overdueHours;

    }

    /** 趋势图返回 */
    @Schema(description = "售后趋势")
    @Data
    public static class Trend {

        @Schema(description = "天数（固定 30）", example = "30")
        private Integer days = 30;

        @Schema(description = "从早到晚，缺天的补 0")
        private List<TrendPoint> points;

    }

}
