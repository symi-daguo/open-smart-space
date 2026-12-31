/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 账实核对结果
 *
 * 「账」= stock_balance.quantity，「实」= stock_flow 的入库减出库汇总。
 * 两者不一致只有几种可能：有人绕过接口直接改库、历史数据没有流水、或者写入过程出过 bug。
 * 客户发现对不上账时，这是他唯一能自查的手段 —— 所以除了逐行差异，还要给出「有流水但无余额行」的数量：
 * 余额行被逻辑删除而流水还在，也是一种账实不符。
 */
@Schema(description = "管理后台 - 库存账实核对 Response VO")
@Data
public class StockBalanceCheckRespVO {

    @Schema(description = "参与核对的余额行数（已按筛选条件过滤）")
    private Integer balanceCount;

    @Schema(description = "存在差异的余额行数")
    private Integer mismatchCount;

    @Schema(description = "差异数量合计（流水汇总 - 账面数量）")
    private Integer diffTotal;

    @Schema(description = "有流水但没有对应余额行的 key 数（余额行被删/从未建行）")
    private Integer flowOnlyCount;

    @Schema(description = "有差异的行（最多返回 200 行，按差异绝对值倒序）")
    private List<StockBalanceRespVO> rows;

}
