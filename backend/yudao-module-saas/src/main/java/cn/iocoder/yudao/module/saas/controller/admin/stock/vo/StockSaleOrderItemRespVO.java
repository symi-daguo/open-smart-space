/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 销售明细 Response VO
 *
 * productName / productModel / productUnit 不在 DO 上，由 Service 一次 IN 查询补齐，
 * 避免明细页逐行查产品。
 *
 * snCodes 由 Service 按「出库单号 + 产品」从 stock_sn_log 反查：
 *   SN 不落明细表（一个 SN 一行台账已经够了），但详情页必须能看到这行发的是哪几个码。
 */
@Schema(description = "管理后台 - 销售明细 Response VO")
@Data
public class StockSaleOrderItemRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "销售单编号")
    private Long orderId;

    @Schema(description = "产品编号")
    private Long productId;
    @Schema(description = "产品名称")
    private String productName;
    @Schema(description = "产品型号")
    private String productModel;
    @Schema(description = "单位")
    private String productUnit;
    /**
     * 产品是否启用 SN 管理
     *
     * 出库弹窗靠这个字段决定「这一行要不要扫码」：
     * 让前端自己猜（比如看有没有 SN 历史）会在第一次出库时判断错，
     * 而判断错的代价是一整张单回滚。
     */
    @Schema(description = "产品是否启用 SN 管理")
    private Boolean productEnableSn;

    @Schema(description = "批次号，空表示不分批次")
    private String batchNo;

    @Schema(description = "数量")
    private Integer quantity;
    @Schema(description = "单价")
    private BigDecimal price;
    @Schema(description = "金额")
    private BigDecimal amount;
    @Schema(description = "是否赠品")
    private Boolean gift;

    @Schema(description = "该行已出库的 SN 码（产品启用 SN 管理时才有）")
    private List<String> snCodes;

    @Schema(description = "行备注")
    private String remark;

}
