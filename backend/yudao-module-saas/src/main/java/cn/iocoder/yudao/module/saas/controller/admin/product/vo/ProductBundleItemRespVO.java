/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 套餐子项 Response VO")
@Data
public class ProductBundleItemRespVO {

    private Long id;
    private Long itemProductId;
    private String itemName;
    private String itemModel;
    private String itemImageUrl;
    private Integer itemStatus;
    private BigDecimal quantity;
    private BigDecimal discountRate;
    private BigDecimal itemMarketPrice;
    @Schema(description = "子项小计 = 子项市场价 × 数量 × 折扣率 / 100")
    private BigDecimal subtotal;
    private Integer sort;
}