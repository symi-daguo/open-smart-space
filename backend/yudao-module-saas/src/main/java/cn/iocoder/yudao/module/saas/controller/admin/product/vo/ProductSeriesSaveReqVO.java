/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 产品系列新增/修改 Request VO")
@Data
public class ProductSeriesSaveReqVO {

    private Long id;

    @Schema(description = "父系列编号，0 表示顶级", example = "0")
    private Long parentId;

    @Schema(description = "系列名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "系列名称不能为空")
    @Size(max = 64, message = "系列名称不能超过 64 个字符")
    private String name;

    @Schema(description = "排序", example = "0")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注")
    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}