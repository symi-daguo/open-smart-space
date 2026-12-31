/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 产品图片新增 Request VO")
@Data
public class ProductImageSaveReqVO {

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "产品编号不能为空")
    private Long productId;

    @Schema(description = "图片地址", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://cdn.example.com/p/switch-01.jpg")
    @NotEmpty(message = "图片地址不能为空")
    @Size(max = 500, message = "图片地址不能超过 500 个字符")
    private String url;

    @Schema(description = "图片类型：1 主图 2 场景图 3 参数图 4 安装图 5 其他", example = "5")
    private Integer imageType;

    @Schema(description = "图片分组编号（可空）")
    private Long groupId;

    @Schema(description = "排序，小的在前（不传则排在最后）")
    private Integer sort;

    @Schema(description = "文件字节数")
    private Integer fileSize;

    @Schema(description = "宽（像素）")
    private Integer width;

    @Schema(description = "高（像素）")
    private Integer height;
}
