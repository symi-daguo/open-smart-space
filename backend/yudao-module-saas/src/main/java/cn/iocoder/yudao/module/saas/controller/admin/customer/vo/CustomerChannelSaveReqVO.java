/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 渠道 新增 / 修改 Request VO
 */
@Schema(description = "管理后台 - 获客渠道新增/修改 Request VO")
@Data
public class CustomerChannelSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "渠道名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "小区地推")
    @NotBlank(message = "渠道名称不能为空")
    @Size(max = 64, message = "渠道名称不能超过 64 字")
    private String name;

    @Schema(description = "渠道编码（对接投放平台用，可空）", example = "COMMUNITY_2026")
    @Size(max = 64, message = "渠道编码不能超过 64 字")
    private String code;

    @Schema(description = "排序值，小的在前", example = "1")
    private Integer sort;

    @Schema(description = "是否启用：1 启用 0 停用", example = "1")
    private Integer enabled;
}
