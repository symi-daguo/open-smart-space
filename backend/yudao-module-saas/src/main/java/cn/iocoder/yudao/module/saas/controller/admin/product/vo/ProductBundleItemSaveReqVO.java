/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 套餐子项 Request VO")
@Data
public class ProductBundleItemSaveReqVO {

    private Long id;

    @Schema(description = "子产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "子产品不能为空")
    private Long itemProductId;

    @Schema(description = "数量", example = "1")
    @NotNull(message = "数量不能为空")
    @DecimalMin(value = "0.01", message = "数量必须大于 0")
    private BigDecimal quantity;

    @Schema(description = "子项折扣率百分比（100 表示原价）", example = "100")
    @DecimalMin(value = "0.01", message = "折扣率必须大于 0")
    @DecimalMax(value = "100", message = "折扣率不能超过 100")
    private BigDecimal discountRate;

    private Integer sort;
}