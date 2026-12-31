/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 工作台卡片配置 Response VO")
@Data
public class WorkbenchWidgetRespVO {

    private Long id;

    @Schema(description = "稳定标识", example = "kpi.month.sign")
    private String widgetKey;

    @Schema(description = "kpi / chart / panel / table")
    private String widgetType;

    private String label;

    private Boolean enabled;

    private Integer sort;
}
