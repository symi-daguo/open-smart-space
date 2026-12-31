/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 备货单新增 / 修改 Request VO
 *
 * 只允许在「草稿」阶段提交明细：备货中再改数量，等于「已经去备货了却发现清单变了」，
 * 到货数量与单据对不上，入库时校验会直接卡住。
 */
@Schema(description = "管理后台 - 备货单新增/修改 Request VO")
@Data
public class PurchaseStockPrepSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "归属门店/部门")
    private Long deptId;

    @Schema(description = "备货仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择备货仓库")
    private Long warehouseId;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "备货明细，至少一行")
    @Valid
    @NotEmpty(message = "备货单至少要有一行明细")
    private List<Item> items;

    /** 备货明细行 */
    @Data
    public static class Item {
        @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "明细必须选产品")
        private Long productId;

        @Schema(description = "计划备货数量", example = "50")
        private Integer prepQty;

        @Schema(description = "批次号；产品开了批次管理时必填")
        private String batchNo;

        @Schema(description = "入库成本价；留空取产品当前成本价", example = "88.00")
        private BigDecimal costPrice;

        @Schema(description = "备注")
        private String remark;
    }

}
