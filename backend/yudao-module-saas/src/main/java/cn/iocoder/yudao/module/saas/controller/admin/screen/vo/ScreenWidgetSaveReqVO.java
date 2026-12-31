/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.screen.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "大屏组件配置修改 Request VO")
@Data
public class ScreenWidgetSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "后台显示名")
    private String label;

    @Schema(description = "是否显示")
    private Boolean enabled;

    @Schema(description = "排序，小的在前")
    private Integer sort;

    @Schema(description = "数据参数 JSON，如 {\"projectId\":123,\"domains\":[\"light\",\"switch\"]}")
    private String configJson;
}
