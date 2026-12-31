/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ResolvedPriceRespVO;

import java.util.Collection;
import java.util.List;

/**
 * 报价取价 Service
 *
 * 优先级（命中即返回，并把命中的规则名一并带出去，前端要显示「来自客户专属价」）：
 *   1 客户专属价        prd_customer_product.price（业务员为这个客户单独谈的价）
 *   2 客户等级价        客户挂的价格等级；覆盖价优先，否则 折扣率 × 最低零售价
 *   3 产品等级底价      默认等级算出来的价（客户没挂等级时的兜底）；没有默认等级则用产品自身的等级基准价
 *   4 最低零售价        prd_product.min_retail_price（报价硬下限）
 *   5 市场价            连最低零售价都没填时的最后兜底，避免报价单出现空价
 *
 * 为什么一定要返回规则名：销售在客户面前被问「为什么是 169 不是 199」，
 * 只有价格没有来源，只能回后台一张张翻等级表。
 */
public interface ProductPriceService {

    // ==================== 命中规则编码（前端按 code 判断，不要按中文名） ====================
    String RULE_CUSTOMER_PRODUCT = "CUSTOMER_PRODUCT_PRICE";
    String RULE_CUSTOMER_LEVEL = "CUSTOMER_LEVEL_PRICE";
    String RULE_PRODUCT_LEVEL = "PRODUCT_LEVEL_PRICE";
    String RULE_PRODUCT_LEVEL_BASE = "PRODUCT_LEVEL_BASE";
    String RULE_MIN_RETAIL = "MIN_RETAIL_PRICE";
    String RULE_MARKET = "MARKET_PRICE";
    String RULE_NONE = "NONE";

    /**
     * 单个产品的取价
     *
     * @param productId  产品编号
     * @param customerId 客户编号；允许为空（没挂客户时只按产品等级取价）
     * @return 命中规则、价格、等级信息
     */
    ResolvedPriceRespVO resolvePrice(Long productId, Long customerId);

    /**
     * 批量取价（客户产品库列表页一页 20 个产品用）
     *
     * 客户、等级、覆盖价一次性查完，不逐个产品走一遍 resolvePrice，
     * 否则一页就是 80 多次查询。
     */
    List<ResolvedPriceRespVO> resolvePriceList(Collection<Long> productIds, Long customerId);

}
