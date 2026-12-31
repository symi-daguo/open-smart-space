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
 * 门窗开口新增 / 修改
 */
@Schema(description = "管理后台 - 门窗开口保存 Request VO")
@Data
public class PlanOpeningSaveReqVO {

    private Long id;

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "所属墙段", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开口必须挂在某段墙上")
    private Long wallId;

    @Schema(description = "1 门 / 2 窗 / 3 洞", example = "1")
    private Integer openingType;

    @Schema(description = "在墙段上的位置 0~1（0.5 = 居中）", example = "0.5")
    @DecimalMin(value = "0", message = "位置必须在 0~1 之间")
    @DecimalMax(value = "1", message = "位置必须在 0~1 之间")
    private BigDecimal offsetRatio;

    @Schema(description = "宽度（原图像素）", example = "60")
    private Integer widthPx;

    @Schema(description = "材质键；空则按类型取默认")
    private String material;

    @Schema(description = "绑定门磁/窗磁（iot_device.id）")
    private Long deviceId;

    @Schema(description = "手动开合：0 关 / 1 开")
    private Integer manualState;

    private BigDecimal heightM;

    private Integer sort;

}
