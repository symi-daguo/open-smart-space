/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 库存流水 Response VO")
@Data
public class StockFlowRespVO {

    private Long id;

    private Long warehouseId;
    private String warehouseName;

    private Long productId;
    private String productName;
    private String productModel;
    private String productUnit;

    @Schema(description = "单据类型：IN / OUT / TRANSFER / PICKOUT")
    private String bizType;
    private String bizTypeLabel;

    @Schema(description = "来源单号，采购入库存采购单号，领料存 PRJ-项目编号")
    private String bizNo;

    @Schema(description = "来源单据类型：1 采购 2 项目 3 调拨 4 盘点 5 其他，空表示手工录入")
    private Integer sourceType;
    private String sourceTypeLabel;

    @Schema(description = "批次号，空表示不分批次")
    private String batchNo;

    @Schema(description = "方向：1 入库 2 出库")
    private Integer direction;

    private Integer quantity;
    private Integer beforeQty;
    private Integer afterQty;

    private BigDecimal costPrice;
    private String remark;

    private String creator;
    private LocalDateTime createTime;

}
