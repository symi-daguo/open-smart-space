/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 维护产品各等级覆盖价 Request VO")
@Data
public class ProductLevelPriceSaveReqVO {

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "产品编号不能为空")
    private Long productId;

    /**
     * 只提交「本次改动」的行；price 为 null 表示清除覆盖（回到按折扣自动算）。
     * 不做成「全量覆盖」：前端表单只渲染了有权限看到的等级，
     * 按全量提交会把无权限等级上的覆盖价当成「没填」删掉。
     */
    @Schema(description = "覆盖价明细，price 为空表示清除覆盖", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    private List<Item> items;

    @Schema(description = "单个等级的覆盖价")
    @Data
    public static class Item {

        @Schema(description = "价格等级编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "价格等级编号不能为空")
        private Long priceLevelId;

        @Schema(description = "覆盖价；null 表示清除覆盖，按折扣率自动算")
        private BigDecimal price;

    }

}
