/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 户型图风格变体
 */
@Schema(description = "管理后台 - 户型图风格变体 Response VO")
@Data
public class PlanFloorplanVariantRespVO {

    private Long id;

    private Long floorplanId;

    @Schema(description = "blueprint / sketch / warm / dark / original", example = "blueprint")
    private String style;

    @Schema(description = "中文名", example = "蓝图")
    private String name;

    private String imageUrl;

    private Integer imageWidth;
    private Integer imageHeight;

    @Schema(description = "builtin / ai")
    private String source;

    @Schema(description = "是否当前正在使用")
    private Boolean active;
}
