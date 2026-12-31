/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 客户全景（跨模块关联聚合）
 *
 * <p>回答的是客户列表回答不了的问题：「这个客户在我们这里到底走到哪一步了」——
 * 方案报了几份、合同签了多少钱、项目施工到哪、有没有未关的售后单、现场装了多少台设备。
 * 只读聚合，不改任何业务表；数据范围沿用客户本身的部门范围（越权按客户不存在返回）。
 */
@Schema(description = "管理后台 - 客户全景 Response VO")
@Data
public class CustomerOverviewRespVO {

    // ==================== 基础信息 ====================

    @Schema(description = "客户编号")
    private Long id;

    @Schema(description = "客户编号（业务）")
    private String customerNo;

    @Schema(description = "客户姓名")
    private String name;

    @Schema(description = "联系电话（已脱敏）")
    private String phone;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "地址")
    private String address;

    @Schema(description = "客户状态")
    private Integer status;

    @Schema(description = "客户级别")
    private Integer level;

    @Schema(description = "施工阶段")
    private String stage;

    // ==================== 汇总指标 ====================

    @Schema(description = "方案数")
    private Integer planCount;

    @Schema(description = "合同数")
    private Integer contractCount;

    @Schema(description = "已签署合同数")
    private Integer signedContractCount;

    @Schema(description = "已签署合同金额合计")
    private BigDecimal signedContractAmount;

    @Schema(description = "项目数")
    private Integer projectCount;

    @Schema(description = "在建项目数（待开工 + 施工中）")
    private Integer ongoingProjectCount;

    @Schema(description = "售后工单数")
    private Integer aftersaleCount;

    @Schema(description = "未完结售后工单数")
    private Integer openAftersaleCount;

    @Schema(description = "设备数（挂在客户项目下的设备）")
    private Integer deviceCount;

    @Schema(description = "在线设备数")
    private Integer onlineDeviceCount;

    // ==================== 最近记录（各取最近若干条） ====================

    @Schema(description = "最近方案")
    private List<Item> plans;

    @Schema(description = "最近合同")
    private List<Item> contracts;

    @Schema(description = "最近项目")
    private List<Item> projects;

    @Schema(description = "最近售后工单")
    private List<Item> aftersales;

    @Schema(description = "设备清单（最多 20 台）")
    private List<Item> devices;

    /**
     * 全景里的一条关联记录：不同模块字段含义略有差异，统一用同一组字段承载，
     * 前端只按 kind 决定点击跳哪一页。
     */
    @Schema(description = "管理后台 - 客户全景关联记录")
    @Data
    public static class Item {

        @Schema(description = "记录编号")
        private Long id;

        @Schema(description = "业务单号 / 实体 ID")
        private String no;

        @Schema(description = "标题 / 摘要")
        private String title;

        @Schema(description = "状态值")
        private Integer status;

        @Schema(description = "状态文案")
        private String statusLabel;

        @Schema(description = "金额（方案/合同）")
        private BigDecimal amount;

        @Schema(description = "附加说明（如设备区域 / 问题描述）")
        private String extra;

        @Schema(description = "时间（创建 / 签署 / 更新）")
        private java.time.LocalDateTime time;
    }
}