/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 销售单 Response VO
 *
 * 列表页不返回 items（一页 20 张单 × 上百行明细会撑爆响应），只有详情带明细；
 * 列表页展示主表上冗余的 itemCount / totalQty / totalAmount。
 */
@Schema(description = "管理后台 - 销售单 Response VO")
@Data
public class StockSaleOrderRespVO {

    @Schema(description = "销售单编号")
    private Long id;

    @Schema(description = "销售单号")
    private String orderNo;

    @Schema(description = "客户编号")
    private Long customerId;
    @Schema(description = "客户名称")
    private String customerName;

    @Schema(description = "收货地址")
    private String receiveAddress;

    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "仓库名称")
    private String warehouseName;

    @Schema(description = "状态：1 草稿 2 待出库 3 已出库 4 已作废")
    private Integer status;
    @Schema(description = "状态文案，前端直接展示")
    private String statusLabel;

    @Schema(description = "销售员编号")
    private Long salesmanId;
    @Schema(description = "销售员姓名")
    private String salesmanName;

    @Schema(description = "下单时间")
    private LocalDateTime orderTime;
    @Schema(description = "出库时间")
    private LocalDateTime outTime;

    @Schema(description = "明细行数")
    private Integer itemCount;
    @Schema(description = "数量合计")
    private Integer totalQty;
    @Schema(description = "金额合计")
    private BigDecimal totalAmount;
    @Schema(description = "优惠金额")
    private BigDecimal discountAmount;
    @Schema(description = "实收金额")
    private BigDecimal actualAmount;

    @Schema(description = "作废原因")
    private String cancelReason;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "明细，仅详情接口返回")
    private List<StockSaleOrderItemRespVO> items;

}
