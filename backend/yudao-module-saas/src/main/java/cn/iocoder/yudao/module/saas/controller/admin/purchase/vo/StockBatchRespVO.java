/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 批次台账 Response VO")
@Data
public class StockBatchRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "产品编号")
    private Long productId;
    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "产品名称")
    private String productName;
    @Schema(description = "产品型号")
    private String productModel;
    @Schema(description = "单位")
    private String unit;

    @Schema(description = "批次号")
    private String batchNo;

    @Schema(description = "生产日期")
    private LocalDate produceDate;
    @Schema(description = "有效期")
    private LocalDate expireDate;

    @Schema(description = "现存数量")
    private Integer quantity;
    @Schema(description = "成本价")
    private BigDecimal costPrice;
    @Schema(description = "金额 = quantity * costPrice")
    private BigDecimal amount;

    @Schema(description = "供应商编号")
    private Long supplierId;
    @Schema(description = "供应商名称")
    private String supplierName;

    @Schema(description = "来源单据号")
    private String sourceNo;

    @Schema(description = "距离过期的天数，负数表示已过期，null 表示不限期")
    private Long daysToExpire;
    @Schema(description = "是否已过期")
    private Boolean expired;

    @Schema(description = "备注")
    private String remark;
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
