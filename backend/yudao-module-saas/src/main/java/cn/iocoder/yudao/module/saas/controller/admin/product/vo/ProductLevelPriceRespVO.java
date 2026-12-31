/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 产品的各等级价格 Response VO")
@Data
public class ProductLevelPriceRespVO {

    private Long priceLevelId;
    private String levelName;
    private String levelCode;

    @Schema(description = "折扣率 0.01~1.00", example = "0.8500")
    private BigDecimal discountRate;

    private Boolean isDefault;
    private Integer levelStatus;

    @Schema(description = "按折扣率自动算出来的价 = 折扣率 × 最低零售价；最低零售价为空时为 null")
    private BigDecimal autoPrice;

    @Schema(description = "手工覆盖价；null 表示没覆盖，取价按 autoPrice")
    private BigDecimal overridePrice;

    @Schema(description = "该等级最终生效价 = overridePrice 优先，否则 autoPrice")
    private BigDecimal finalPrice;

    @Schema(description = "是否被手工覆盖过（前端据此把输入框标成「已覆盖」）")
    private Boolean overridden;

}
