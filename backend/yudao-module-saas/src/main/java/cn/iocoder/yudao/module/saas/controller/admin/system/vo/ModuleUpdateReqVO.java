/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 修改板块开关")
@Data
public class ModuleUpdateReqVO {

    @Schema(description = "板块编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "plan")
    @NotNull(message = "板块编码不能为空")
    private String code;

    @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;

    @Schema(description = "排序，空表示使用默认值")
    private Integer sort;
}