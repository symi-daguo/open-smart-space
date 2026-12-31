/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 产品 3D 模型入库 Request VO
 *
 * <p>尺寸一律用毫米（与 prd_product.base_param、products.json 的约定一致），
 * 服务端再换算成米与 GLB 实测包围盒比对 —— 建模师手里拿到的永远是产品册上的 mm 数。
 */
@Schema(description = "管理后台 - 产品 3D 模型入库 Request VO")
@Data
public class ProductModelIngestReqVO {

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "产品编号不能为空")
    private Long productId;

    @Schema(description = "LOD：1=品类共享低模（≤2000 面/≤100KB） 2=单品精模（≤15000 面/≤500KB）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "lod 不能为空")
    @Min(value = 1, message = "lod 只能是 1 或 2")
    @Max(value = 2, message = "lod 只能是 1 或 2")
    private Integer lod;

    @Schema(description = "声明宽度（毫米，面板横向）", requiredMode = Schema.RequiredMode.REQUIRED, example = "86")
    @NotNull(message = "expectW 不能为空（毫米）")
    @DecimalMin(value = "0.001", message = "expectW 必须大于 0")
    @DecimalMax(value = "20000", message = "expectW 不合理（毫米，上限 20000）")
    private BigDecimal expectW;

    @Schema(description = "声明高度（毫米，面板纵向）", requiredMode = Schema.RequiredMode.REQUIRED, example = "86")
    @NotNull(message = "expectH 不能为空（毫米）")
    @DecimalMin(value = "0.001", message = "expectH 必须大于 0")
    @DecimalMax(value = "20000", message = "expectH 不合理（毫米，上限 20000）")
    private BigDecimal expectH;

    @Schema(description = "声明厚度（毫米，垂直墙面方向）", requiredMode = Schema.RequiredMode.REQUIRED, example = "34.7")
    @NotNull(message = "expectD 不能为空（毫米）")
    @DecimalMin(value = "0.001", message = "expectD 必须大于 0")
    @DecimalMax(value = "20000", message = "expectD 不合理（毫米，上限 20000）")
    private BigDecimal expectD;

    @Schema(description = "材质风格：default / glass / white，不传按 default", example = "default")
    @Size(max = 32, message = "材质风格不能超过 32 个字符")
    private String materialStyle;

}
