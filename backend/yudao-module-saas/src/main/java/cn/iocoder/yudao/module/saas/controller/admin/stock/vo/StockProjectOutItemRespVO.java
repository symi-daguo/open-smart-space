/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 项目出货明细 Response VO")
@Data
public class StockProjectOutItemRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "出货单编号")
    private Long outId;

    @Schema(description = "产品编号")
    private Long productId;
    @Schema(description = "产品名称")
    private String productName;
    @Schema(description = "产品型号")
    private String productModel;
    @Schema(description = "单位")
    private String productUnit;

    @Schema(description = "产品是否启用 SN 管理")
    private Boolean productEnableSn;

    @Schema(description = "批次号")
    private String batchNo;

    @Schema(description = "数量")
    private Integer quantity;
    @Schema(description = "成本价快照")
    private BigDecimal costPrice;
    @Schema(description = "成本金额")
    private BigDecimal amount;

    @Schema(description = "施工阶段")
    private String stageName;

    @Schema(description = "该行已出货的 SN 码（产品启用 SN 管理时才有）")
    private List<String> snCodes;

    @Schema(description = "行备注")
    private String remark;

}
