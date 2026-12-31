/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 财务报表条目 Response VO
 *
 * 按月份 / 按项目两个维度共用：label 是横轴文案，incomeTotal / expenseTotal 是纵轴数值。
 * 项目维度会批量回查项目名称（一次 IN 查询），label 用真实项目名；
 * 项目已被删除或查不到时退回「项目 {id}」，不把雪花 ID 直接画在横轴上。
 */
@Schema(description = "管理后台 - 财务报表条目 Response VO")
@Data
public class FinanceReportItemRespVO {

    @Schema(description = "横轴标签：YYYY-MM 或 项目名称", example = "yyyy-MM")
    private String label;

    @Schema(description = "项目编号（仅 project 维度有值）")
    private Long projectId;

    @Schema(description = "项目名称（仅 project 维度、且查得到时有值）", example = "大锅小区 3-1801")
    private String projectName;

    @Schema(description = "收入合计")
    private BigDecimal incomeTotal = BigDecimal.ZERO;

    @Schema(description = "支出合计")
    private BigDecimal expenseTotal = BigDecimal.ZERO;
}
