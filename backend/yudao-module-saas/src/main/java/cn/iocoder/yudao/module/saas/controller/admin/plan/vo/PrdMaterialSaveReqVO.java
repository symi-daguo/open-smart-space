/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 材料库新增 / 修改 Request VO
 *
 * 不校验价格为「正数」而是「非负」：很多辅材是随货赠送或内部摊销，
 * 成本价 0 是合法状态，拦掉反而会让人填一个假的 0.01。
 * 负数则一定是错（会把方案材料小计冲成负数）。
 */
@Schema(description = "管理后台 - 材料库新增/修改 Request VO")
@Data
public class PrdMaterialSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "材料名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "超五类网线")
    @NotEmpty(message = "材料名称不能为空")
    private String name;

    @Schema(description = "型号", example = "CAT5E-305M")
    private String model;

    @Schema(description = "单位", example = "米")
    private String unit;

    @Schema(description = "分类", example = "线缆")
    private String category;

    @Schema(description = "规格", example = "0.5mm² 无氧铜")
    private String spec;

    @Schema(description = "成本价")
    private BigDecimal costPrice;

    @Schema(description = "售价（配单时默认带出的单价）")
    private BigDecimal salePrice;

    @Schema(description = "供应商编号")
    private Long supplierId;

    @Schema(description = "状态：0 有效 1 停用", example = "0")
    private Integer status;
}
