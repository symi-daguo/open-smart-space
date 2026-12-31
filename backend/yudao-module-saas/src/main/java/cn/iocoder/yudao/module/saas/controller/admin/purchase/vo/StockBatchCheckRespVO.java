/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 批次与库存一致性校验 Response VO
 *
 * 「批次合计」= stock_batch 里该产品的 quantity 之和，
 * 「库存合计」= stock_balance 里该产品的 quantity 之和（含所有仓库、所有批次行）。
 *
 * 两者必须相等。差值的意义要分开看：
 *   - balanceQty > batchQty：有人绕过批次登记直接入库（或采购入库没填批次号）；
 *   - batchQty > balanceQty：批次记了货但库存没进去，多半是入库事务失败了。
 * 结论栏不给「自动修」，差异是账实问题，得人去看，自动修只会把错的地方盖住。
 */
@Schema(description = "管理后台 - 批次库存一致性校验 Response VO")
@Data
public class StockBatchCheckRespVO {

    @Schema(description = "是否全部一致")
    private Boolean consistent;

    @Schema(description = "参与校验的产品数")
    private Integer productCount;

    @Schema(description = "存在差异的产品数")
    private Integer diffCount;

    @Schema(description = "差异明细（只返回有差异的产品）")
    private List<DiffRow> rows;

    @Schema(description = "单产品差异行")
    @Data
    public static class DiffRow {
        private Long productId;
        private String productName;
        private String productModel;
        /** 批次台账合计 */
        private Integer batchQty;
        /** 库存余额合计 */
        private Integer balanceQty;
        /** 差值 = balanceQty - batchQty，正数表示库存多、批次少登记 */
        private Integer diffQty;
        /** 差异说明，直接给运营看 */
        private String reason;
    }

}
