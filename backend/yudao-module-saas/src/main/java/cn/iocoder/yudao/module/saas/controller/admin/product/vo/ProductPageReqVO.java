/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 产品分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductPageReqVO extends PageParam {

    @Schema(description = "统一关键词（名称/型号/条码/拼音/首字母，忽略大小写）")
    private String keyword;

    @Schema(description = "产品名称（模糊）")
    private String name;

    @Schema(description = "产品系列编号")
    private Long seriesId;

    @Schema(description = "型号（模糊）")
    private String model;

    @Schema(description = "条码（模糊）")
    private String barcode;

    @Schema(description = "类别编号")
    private Long categoryId;

    @Schema(description = "品牌编号")
    private Long brandId;

    @Schema(description = "状态")
    private Integer status;

    @Schema(description = "是否常用")
    private Boolean isCommon;

    @Schema(description = "可见范围筛选：1 只看私有 2 只看公开；不传表示「私有 + 公开」都看")
    private Integer scope;
}
