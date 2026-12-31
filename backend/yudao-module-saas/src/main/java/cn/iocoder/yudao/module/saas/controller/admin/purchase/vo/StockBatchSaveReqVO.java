/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 批次登记 Request VO
 *
 * 「登记批次」与「入库」是同一件事的两个视角，这里做成可选：
 *   - stockInQty > 0：登记批次 **并** 真实入库（走 StockService.stockIn，写库存流水）；
 *   - stockInQty 为空/0：只建批次台账（用于补录历史批次，或先建批次后到货）。
 *
 * 为什么允许第二种：很多门店是「货先到了才想起来补批次」，
 * 强制必须同时入库会让人干脆不登记，批次模块又回到零实现。
 */
@Schema(description = "管理后台 - 批次登记 Request VO")
@Data
public class StockBatchSaveReqVO {

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择产品")
    private Long productId;

    @Schema(description = "批次号", requiredMode = Schema.RequiredMode.REQUIRED, example = "20261029A")
    @NotNull(message = "批次号不能为空")
    private String batchNo;

    @Schema(description = "生产日期")
    private LocalDate produceDate;

    @Schema(description = "有效期；FEFO 排序依据，可空表示不限期")
    private LocalDate expireDate;

    @Schema(description = "入库数量；填了才会真实写库存，可空")
    private Integer stockInQty;

    @Schema(description = "入库仓库编号；stockInQty > 0 时必填")
    private Long warehouseId;

    @Schema(description = "成本价；留空取产品当前成本价", example = "88.00")
    private BigDecimal costPrice;

    @Schema(description = "供应商编号")
    private Long supplierId;

    @Schema(description = "来源单据号")
    private String sourceNo;

    @Schema(description = "备注")
    private String remark;

}
