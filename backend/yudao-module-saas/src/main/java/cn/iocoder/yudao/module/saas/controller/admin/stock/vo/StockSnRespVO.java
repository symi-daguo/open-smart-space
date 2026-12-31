/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - SN 台账 Response VO")
@Data
public class StockSnRespVO {

    @Schema(description = "台账编号")
    private Long id;

    @Schema(description = "产品编号")
    private Long productId;
    @Schema(description = "产品名称")
    private String productName;
    @Schema(description = "产品型号")
    private String productModel;

    @Schema(description = "SN 码")
    private String snCode;

    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "仓库名称")
    private String warehouseName;

    @Schema(description = "批次号")
    private String batchNo;

    @Schema(description = "状态：1 在库 2 已出库 3 已退回 4 已报废")
    private Integer status;
    @Schema(description = "状态文案")
    private String statusLabel;

    @Schema(description = "入库单据号")
    private String inBizNo;
    @Schema(description = "入库时间")
    private LocalDateTime inTime;

    @Schema(description = "出库单据号")
    private String outBizNo;
    @Schema(description = "出库来源：1 销售单 2 项目出货 3 其他")
    private Integer outType;
    @Schema(description = "出库来源文案")
    private String outTypeLabel;
    @Schema(description = "出库时间")
    private LocalDateTime outTime;

    @Schema(description = "客户编号")
    private Long customerId;
    @Schema(description = "客户名称")
    private String customerName;
    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
