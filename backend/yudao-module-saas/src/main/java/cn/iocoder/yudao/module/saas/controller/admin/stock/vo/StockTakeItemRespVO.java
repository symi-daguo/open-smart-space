/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 盘点明细 Response VO
 *
 * productName / productModel / productUnit 不在 DO 上，由 Service 用一次 IN 查询补全，
 * 避免盘点录入页逐行查产品（100 行就是 100 次查询）。
 */
@Schema(description = "管理后台 - 盘点明细 Response VO")
@Data
public class StockTakeItemRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "盘点单编号")
    private Long takeId;

    @Schema(description = "产品编号")
    private Long productId;
    @Schema(description = "产品名称")
    private String productName;
    @Schema(description = "产品型号")
    private String productModel;
    @Schema(description = "单位")
    private String productUnit;

    @Schema(description = "批次号，空表示不分批次")
    private String batchNo;

    @Schema(description = "账面数量")
    private Integer bookQty;
    @Schema(description = "实盘数量，null 表示尚未录入")
    private Integer actualQty;
    @Schema(description = "差异数量 = 实盘 - 账面，正数盘盈、负数盘亏")
    private Integer diffQty;

    @Schema(description = "快照成本价")
    private BigDecimal costPrice;
    @Schema(description = "差异金额")
    private BigDecimal diffAmount;

    @Schema(description = "行备注")
    private String remark;

}
