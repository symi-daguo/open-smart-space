/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 方案交付概览（方案清单卡片 / 户型图板块共用）
 *
 * <p><b>为什么单独一个 VO 而不是给 {@link PlanRespVO} 加字段</b>：
 * 方案列表页是财务视角（金额、毛利、折扣），这里要的是**交付视角**
 * （图传了没、点位布了没、设备绑了没、链接发出去没）。
 * 两类字段混进同一个 VO，列表接口就得为卡片多跑 5 个子查询 ——
 * 财务页根本不需要这些数字，白付代价。
 *
 * <p>数据一次聚合拿全：每张卡片要显示 6 个计数，逐个调接口就是 N+1，
 * 一页 12 张卡片能打出 70 多次请求。
 */
@Data
@Schema(description = "管理后台 - 方案交付概览")
public class PlanDeliveryRespVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long planId;

    @Schema(description = "方案号", example = "FA20261101001")
    private String planNo;

    @Schema(description = "方案名称", example = "大锅小区 三居室全屋智能")
    private String planName;

    @Schema(description = "项目名称", example = "大锅小区 3-1801")
    private String projectName;

    @Schema(description = "客户编号")
    private Long customerId;

    @Schema(description = "客户名称", example = "演示客户")
    private String customerName;

    @Schema(description = "状态", example = "1")
    private Integer status;

    @Schema(description = "折扣", example = "0.88")
    private BigDecimal discount;

    @Schema(description = "原价合计", example = "58000.00")
    private BigDecimal totalAmount;

    @Schema(description = "应付合计", example = "52640.00")
    private BigDecimal finalAmount;

    // ==================== 交付进度 ====================

    @Schema(description = "首层户型图编号（没有底图时为空）")
    private Long floorplanId;

    @Schema(description = "首层户型图地址（卡片缩略图直接用这个）")
    private String floorplanUrl;

    @Schema(description = "首层户型图名称", example = "1 层")
    private String floorplanName;

    @Schema(description = "房间数", example = "8")
    private Integer roomCount;

    @Schema(description = "点位数", example = "22")
    private Integer itemCount;

    @Schema(description = "已定位点位数（有坐标的，未放置的不算）", example = "22")
    private Integer placedCount;

    @Schema(description = "已绑设备点位数", example = "22")
    private Integer boundCount;

    @Schema(description = "有效分享链接数（未撤销、未过期）", example = "2")
    private Integer shareCount;

    @Schema(description = "分享页最近一次被打开的时间")
    private LocalDateTime lastViewTime;

    @Schema(description = "最后更新时间")
    private LocalDateTime updateTime;

    /**
     * 交付阶段：把 6 个计数压成一个能排序、能上色的标签
     *
     * <p>前端不自己拼这个判断 —— 一旦前后端各写一套，
     * 「后端说已绑定、卡片显示未布点」这种矛盾迟早出现，而且没人会去查。
     */
    @Schema(description = "交付阶段：0 待传图 / 1 已传图 / 2 已布点 / 3 已绑设备 / 4 已分享", example = "3")
    private Integer stage;

    @Schema(description = "阶段名称", example = "已绑设备")
    private String stageName;

    @Schema(description = "还差什么才能交付（没有则空）", example = "3 个点位还没绑设备")
    private String todo;
}
