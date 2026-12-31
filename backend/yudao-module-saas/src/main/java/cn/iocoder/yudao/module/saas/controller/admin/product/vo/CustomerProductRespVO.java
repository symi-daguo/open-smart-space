/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 客户产品库 Response VO")
@Data
public class CustomerProductRespVO {

    @Schema(description = "记录编号；回落到公司产品库时为 null（那不是一条客户清单记录）")
    private Long id;

    private Long customerId;

    private Long productId;
    private String productName;
    private String productModel;
    private String productUnit;

    @Schema(description = "产品图片地址")
    private String imageUrl;

    @Schema(description = "市场价")
    private BigDecimal marketPrice;

    @Schema(description = "最低零售价")
    private BigDecimal minRetailPrice;

    @Schema(description = "客户专属价；null 表示按等级取价")
    private BigDecimal price;

    /** 以下三个由取价服务填充，前端直接展示「来自客户专属价」这类文案 */
    @Schema(description = "最终生效价（按 专属价 > 客户等级价 > 产品等级价 > 最低零售价 取）")
    private BigDecimal effectivePrice;

    @Schema(description = "命中的规则编码", example = "CUSTOMER_PRODUCT_PRICE")
    private String effectiveRule;

    @Schema(description = "命中的规则名（前端直接展示）", example = "客户专属价")
    private String effectiveRuleName;

    private Boolean recommended;
    private Integer sort;
    private String remark;

    @Schema(description = "数据来源：CUSTOMER 客户专属清单 / COMPANY 公司产品库（该客户还没建清单时的回落）",
            example = "CUSTOMER")
    private String source;

    private LocalDateTime createTime;

}
