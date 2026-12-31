/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 墙段新增 / 修改
 *
 * id 为空即新增。材质与厚度的默认值放在 Service 里补，
 * 前端只传它真正改过的字段。
 */
@Schema(description = "管理后台 - 墙段保存 Request VO")
@Data
public class PlanWallSaveReqVO {

    private Long id;

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "户型图编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "必须指定画在哪张户型图上")
    private Long floorplanId;

    @NotNull(message = "起点 X 不能为空")
    private BigDecimal x1;
    @NotNull(message = "起点 Y 不能为空")
    private BigDecimal y1;
    @NotNull(message = "终点 X 不能为空")
    private BigDecimal x2;
    @NotNull(message = "终点 Y 不能为空")
    private BigDecimal y2;

    @Schema(description = "1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断", example = "1")
    private Integer wallType;

    @Schema(description = "材质键", example = "drywall")
    private String material;

    @Schema(description = "显示厚度 px", example = "6")
    private Integer thicknessPx;

    @Schema(description = "真实厚度（米）")
    private BigDecimal realThicknessM;

    @Schema(description = "墙体颜色 #RRGGBB；空串 = 跟随材质建议色", example = "#e8e6e1")
    private String color;

    @Schema(description = "不透明度 0~1", example = "1.00")
    @DecimalMin(value = "0", message = "不透明度必须在 0~1 之间")
    @DecimalMax(value = "1", message = "不透明度必须在 0~1 之间")
    private BigDecimal opacity;

    @Schema(description = "3D 矮墙高度（米）", example = "1.30")
    @DecimalMin(value = "0.1", message = "墙高至少要 0.1 米")
    @DecimalMax(value = "4", message = "墙高不超过 4 米")
    private BigDecimal heightM;

    private Integer sort;

}
