/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 批量改价 Request VO")
@Data
public class ProductBulkPriceReqVO {

    @Schema(description = "勾选的产品编号；为空时按筛选条件圈定范围")
    private List<Long> ids;

    @Schema(description = "关键词（名称/型号/条码/拼音）")
    private String keyword;

    private Long categoryId;
    private Long brandId;
    private Long seriesId;

    @Schema(description = "状态筛选：0 有效 1 失效")
    private Integer status;

    @Schema(description = "改价字段：marketPrice / minRetailPrice / levelBasePrice / costPrice",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String priceField;

    @Schema(description = "调整方式：fixed 固定值 / percent 按原价百分比 / delta 增减固定金额",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String mode;

    @Schema(description = "调整值：fixed=目标价；percent=目标比例（100 原价）；delta=增减金额（可为负）",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal value;

    private String remark;
}