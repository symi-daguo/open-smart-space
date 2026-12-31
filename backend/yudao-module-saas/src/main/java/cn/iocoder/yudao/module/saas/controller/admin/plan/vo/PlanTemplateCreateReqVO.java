/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 另存为模板 Request VO
 *
 * 语义是「拿一个现有方案做母版」：后端复制 plan_main + plan_room + plan_item，
 * 副本标记 is_template = TRUE，并从此刻起与源方案完全脱钩（改源方案不影响模板）。
 */
@Schema(description = "管理后台 - 另存为模板 Request VO")
@Data
public class PlanTemplateCreateReqVO {

    @Schema(description = "源方案 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "源方案不能为空")
    private Long planId;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "三居全屋智能标准包")
    @NotEmpty(message = "模板名称不能为空")
    private String name;

    @Schema(description = "模板说明")
    private String description;
}
