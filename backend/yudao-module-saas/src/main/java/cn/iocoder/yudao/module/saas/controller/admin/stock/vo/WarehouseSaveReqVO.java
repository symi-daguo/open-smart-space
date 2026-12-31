/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 仓库新增/修改 Request VO")
@Data
public class WarehouseSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "仓库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "示例总仓")
    @NotEmpty(message = "仓库名称不能为空")
    private String name;

    @Schema(description = "地址", example = "示例市示例区示例路 1 号")
    private String address;

    @Schema(description = "归属部门编号")
    private Long deptId;

    @Schema(description = "仓管员用户编号")
    private Long managerId;

    @Schema(description = "是否默认仓库：1 是 0 否", example = "1")
    private Boolean isDefault;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

}
