/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 产品系列 Response VO")
@Data
public class ProductSeriesRespVO {

    private Long id;
    private Long parentId;
    private String name;
    private Integer sort;
    private Integer status;
    private String remark;
    @Schema(description = "该系列下产品数量")
    private Long productCount;
    @Schema(description = "直接子系列数量")
    private Long childCount;
}