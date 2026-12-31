/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 板块定义与当前状态")
@Data
public class ModuleRespVO {

    @Schema(description = "板块编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "plan")
    private String code;

    @Schema(description = "板块名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "方案报价")
    private String name;

    @Schema(description = "前端根路由", example = "/plan")
    private String path;

    @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean enabled;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer sort;

    @Schema(description = "是否核心板块（不可关闭）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean core;

    @Schema(description = "默认是否启用", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean defaultEnabled;

    @Schema(description = "说明")
    private String description;

    @Schema(description = "依赖的板块编码")
    private List<String> dependsOn;

    @Schema(description = "当前被哪些已关闭的板块依赖（前端提示用）")
    private List<String> blockedBy;
}