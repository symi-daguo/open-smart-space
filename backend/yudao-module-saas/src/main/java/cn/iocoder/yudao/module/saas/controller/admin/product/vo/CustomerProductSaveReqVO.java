/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 客户产品库新增/修改 Request VO")
@Data
public class CustomerProductSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "客户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "客户编号不能为空")
    private Long customerId;

    @Schema(description = "产品编号；修改时可不传（不允许换产品，换就等于删了重建）")
    private Long productId;

    @Schema(description = "客户专属价；留空表示按等级取价")
    private BigDecimal price;

    @Schema(description = "是否推荐")
    private Boolean recommended;

    @Schema(description = "排序，越小越靠前")
    private Integer sort;

    @Schema(description = "备注")
    private String remark;

}
