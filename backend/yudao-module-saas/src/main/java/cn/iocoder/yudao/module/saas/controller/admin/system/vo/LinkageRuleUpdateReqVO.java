/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 板块联动规则 修改 Request VO
 */
@Schema(description = "管理后台 - 板块联动规则 修改 Request VO")
@Data
public class LinkageRuleUpdateReqVO {

    @Schema(description = "规则编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "acceptance.followup")
    @NotBlank(message = "规则编码不能为空")
    private String code;

    @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;

    @Schema(description = "自动建单使用的售后类型编号；启用时必填")
    private Long typeId;
}