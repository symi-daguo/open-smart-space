/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 图片修改：只允许改「怎么归类、怎么排」
 *
 * 刻意不放开 url 和 productId：换图应该是「删掉再传」，
 * 允许直接改 url 会让「主图同步到 prd_product.image_url」这条链路多一个入口，
 * 迟早漏掉一处同步。
 */
@Schema(description = "管理后台 - 产品图片修改 Request VO")
@Data
public class ProductImageUpdateReqVO {

    @Schema(description = "图片编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "图片编号不能为空")
    private Long id;

    @Schema(description = "图片类型：1 主图 2 场景图 3 参数图 4 安装图 5 其他", example = "2")
    private Integer imageType;

    @Schema(description = "图片分组编号（可空）")
    private Long groupId;

    @Schema(description = "排序")
    private Integer sort;
}
