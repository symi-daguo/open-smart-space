/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 报价取价结果
 *
 * 除了价格本身，还必须带「这条价是怎么来的」：
 * 销售在客户面前被问「为什么是 169 不是 199」时，
 * 只有价格没有规则名的话，只能回去一张张翻等级表。
 */
@Schema(description = "管理后台 - 报价取价结果")
@Data
public class ResolvedPriceRespVO {

    private Long productId;
    private String productName;

    private Long customerId;
    private String customerName;

    @Schema(description = "最终生效价", example = "169.15")
    private BigDecimal price;

    @Schema(description = "命中规则编码：CUSTOMER_PRODUCT_PRICE / CUSTOMER_LEVEL_PRICE / PRODUCT_LEVEL_PRICE / "
            + "PRODUCT_LEVEL_BASE / MIN_RETAIL_PRICE / MARKET_PRICE / NONE", example = "CUSTOMER_LEVEL_PRICE")
    private String ruleCode;

    @Schema(description = "命中规则名，前端直接展示（如「客户等级价（金牌代理）」）", example = "客户等级价（金牌代理）")
    private String ruleName;

    @Schema(description = "命中的价格等级编号（客户等级价 / 产品等级价时才有）")
    private Long priceLevelId;

    private String priceLevelName;

    @Schema(description = "命中的等级折扣率")
    private BigDecimal discountRate;

    @Schema(description = "该等级价是否来自手工覆盖（true 时说明折扣率对它不起作用）")
    private Boolean override;

    @Schema(description = "产品最低零售价（报价硬下限，前端据此提示「已低于最低零售价」）")
    private BigDecimal minRetailPrice;

    @Schema(description = "折后价是否低于最低零售价；只有在命中非「最低零售价」规则时才可能为 true")
    private Boolean belowMinRetail;

    @Schema(description = "客户当前挂的价格等级编号（没挂为 null）")
    private Long customerPriceLevelId;

}
