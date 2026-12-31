/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 点位外观（图标 + 尺寸）
 *
 * 与坐标保存分开：坐标是拖动时高频写的，外观是偶尔调的。
 * 混在一个接口里会让「拖一下点位」也带上一堆样式字段，语义不清。
 *
 * 两个字段都是「传了才改」：不传保持原值，避免改颜色时误把尺寸重置。
 */
@Schema(description = "管理后台 - 点位外观 Request VO")
@Data
public class PlanItemStyleReqVO {

    @Schema(description = "点位（明细）编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "点位编号不能为空")
    private Long itemId;

    @Schema(description = "图标标识（来自点位图标库）；传空串表示清空自定义图标")
    private String iconKey;

    @Schema(description = "显示尺寸 px（16~64）；传 null 表示用默认值")
    @Min(value = 16, message = "点位尺寸不能小于 16px，再小就看不清了")
    @Max(value = 64, message = "点位尺寸不能大于 64px，再大会盖住相邻设备")
    private Integer pointSize;

}
