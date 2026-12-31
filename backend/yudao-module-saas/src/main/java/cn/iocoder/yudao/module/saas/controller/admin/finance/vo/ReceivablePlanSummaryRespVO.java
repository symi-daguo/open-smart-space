/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 应收台账顶部汇总条
 *
 * 口径：
 *  - totalAmount / receivedAmount 统计除已取消外的节点；
 *  - outstandingAmount / overdueAmount / overdueCount 与 aging 只统计未收清（待收 / 部分收款）节点。
 */
@Schema(description = "管理后台 - 应收台账汇总 Response VO")
@Data
public class ReceivablePlanSummaryRespVO {

    @Schema(description = "应收总额（除已取消）")
    private BigDecimal totalAmount;

    @Schema(description = "已收金额（除已取消）")
    private BigDecimal receivedAmount;

    @Schema(description = "未收余额合计（未收清节点）")
    private BigDecimal outstandingAmount;

    @Schema(description = "逾期未收余额合计")
    private BigDecimal overdueAmount;

    @Schema(description = "逾期笔数")
    private Long overdueCount;

    @Schema(description = "账龄分布（固定 5 桶，只统计未收清节点）")
    private List<ReceivableAgingBucketVO> aging;
}
