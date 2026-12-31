/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 销售单保存 Request VO（新建与修改共用）
 *
 * id 为空 = 新建；非空 = 修改（只允许草稿状态改）。
 *
 * 金额（amount / totalAmount / actualAmount）一律由服务端算，前端传了也不采信：
 *   让浏览器决定金额，等于把「实收多少钱」交给一个可以被改的页面。
 *   前端传的 price / discountAmount 是**输入**，金额是**结果**。
 */
@Schema(description = "管理后台 - 销售单保存 Request VO")
@Data
public class StockSaleOrderSaveReqVO {

    @Schema(description = "销售单编号，空表示新建")
    private Long id;

    @Schema(description = "客户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择客户")
    private Long customerId;

    @Schema(description = "收货地址", example = "大锅小区 3-1801")
    private String receiveAddress;

    @Schema(description = "出库仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择仓库")
    private Long warehouseId;

    @Schema(description = "销售员编号")
    private Long salesmanId;

    @Schema(description = "下单时间，留空取当前时间")
    private LocalDateTime orderTime;

    @Schema(description = "优惠金额", example = "100.00")
    private BigDecimal discountAmount;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "明细行", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请至少添加一行明细")
    @Valid
    private List<Item> items;

    @Schema(description = "销售明细行")
    @Data
    public static class Item {

        @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "请选择产品")
        private Long productId;

        @Schema(description = "批次号，可空表示不分批次")
        private String batchNo;

        @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "数量必须大于 0")
        private Integer quantity;

        @Schema(description = "成交单价，赠品行忽略", example = "299.00")
        private BigDecimal price;

        @Schema(description = "是否赠品：金额记 0 但仍扣库存")
        private Boolean gift;

        /**
         * 注意：这里**没有** snCodes。
         * SN 是「出库那一刻扫的码」，不是「下单时填的号」——
         * 草稿里存了码，三天后真出库时那批货可能已经被别的单发走了，
         * 单据上留着几个已经不归自己的码，比不填更糟。
         * 所以 SN 在出库动作里录入，见 {@link StockSnShipReqVO}。
         */
        @Schema(description = "行备注")
        private String remark;

    }

}
