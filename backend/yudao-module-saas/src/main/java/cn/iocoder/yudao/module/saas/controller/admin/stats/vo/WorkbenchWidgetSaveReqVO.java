/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 工作台卡片配置保存 Request VO")
@Data
public class WorkbenchWidgetSaveReqVO {

    @Schema(description = "卡片配置列表（整体覆盖：提交的就是保存后生效的全部）",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "至少要配置一张卡片")
    private List<Item> widgets;

    @Schema(description = "单张卡片")
    @Data
    public static class Item {
        @NotNull(message = "卡片标识不能为空")
        private String widgetKey;

        @NotNull(message = "是否显示不能为空")
        private Boolean enabled;

        @NotNull(message = "排序不能为空")
        private Integer sort;
    }
}
