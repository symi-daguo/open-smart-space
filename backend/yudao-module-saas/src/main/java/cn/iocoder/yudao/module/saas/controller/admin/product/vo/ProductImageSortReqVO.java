/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 图片排序项")
@Data
public class ProductImageSortReqVO {

    @Schema(description = "图片编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "图片编号不能为空")
    private Long id;

    @Schema(description = "排序值，小的在前", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "排序值不能为空")
    private Integer sort;
}
