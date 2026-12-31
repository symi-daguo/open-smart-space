/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 库存资金占用 Response VO
 *
 * 对应「第三方网关占 51% 库存资金」这类分析：钱压在哪些货上、比例多少。
 * 结果是所有仓库合并后的口径（按产品汇总），因为老板关心的是「总共有多少钱压在货上」，
 * 不是「某个仓库压了多少」。
 */
@Schema(description = "管理后台 - 库存资金占用 Response VO")
@Data
public class StockCapitalRespVO {

    private Long productId;
    /** 产品名（联表填充） */
    private String productName;
    private String productModel;

    /** 汇总数量 */
    private Integer quantity;
    /** 占用资金 = Σ(quantity * costPrice) */
    private BigDecimal amount;
    /** 占总额百分比，保留一位小数 */
    private BigDecimal percent;

}
