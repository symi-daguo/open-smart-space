/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 图片分组新增/修改 Request VO")
@Data
public class ProductImageGroupSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "分组名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "智能照明")
    @NotEmpty(message = "分组名称不能为空")
    @Size(max = 64, message = "分组名称不能超过 64 个字")
    private String name;

    @Schema(description = "父分组编号，0 或不传表示顶级", example = "0")
    private Long parentId;

    @Schema(description = "排序，小的在前", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "原系统迁移过来的产品组")
    @Size(max = 255, message = "备注不能超过 255 个字")
    private String remark;
}
