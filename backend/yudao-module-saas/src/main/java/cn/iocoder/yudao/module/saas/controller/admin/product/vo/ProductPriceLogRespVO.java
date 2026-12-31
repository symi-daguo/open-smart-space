/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 产品改价审计 Response VO")
@Data
public class ProductPriceLogRespVO {

    private Long id;
    private String batchId;
    private Long productId;
    private String productName;
    private String priceField;
    private BigDecimal oldValue;
    private BigDecimal newValue;
    private String adjustMode;
    private BigDecimal adjustValue;
    private String remark;
    private LocalDateTime createTime;
}