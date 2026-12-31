/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 批量改价结果 Response VO")
@Data
public class ProductBulkPriceRespVO {

    @Schema(description = "预览模式 true；应用模式 false")
    private Boolean preview;

    @Schema(description = "本次改价批次号（仅应用模式返回）")
    private String batchId;

    private Integer total;
    private Integer validCount;
    private Integer blockedCount;
    private Integer appliedCount;

    private List<Row> rows = new ArrayList<>();

    @Data
    public static class Row {
        private Long productId;
        private String productName;
        private String model;
        private String priceField;
        private BigDecimal oldValue;
        private BigDecimal newValue;
        private Boolean valid;
        private String reason;
    }
}