/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 产品规格行 Request VO")
@Data
public class ProductSpecSaveReqVO {

    private Long id;

    @Schema(description = "规格名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "额定功率")
    @NotBlank(message = "规格名称不能为空")
    @Size(max = 64, message = "规格名称不能超过 64 个字符")
    private String specName;

    @Schema(description = "规格值", example = "12")
    @Size(max = 255, message = "规格值不能超过 255 个字符")
    private String specValue;

    @Schema(description = "单位", example = "W")
    @Size(max = 16, message = "单位不能超过 16 个字符")
    private String unit;

    private Integer sort;
}