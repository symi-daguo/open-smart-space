/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ResolvedPriceRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CustomerProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelPriceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CustomerProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.PriceLevelMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.PriceLevelPriceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ProductPriceErrorCode.PRICE_RESOLVE_PRODUCT_NOT_EXISTS;

/**
 * 报价取价 Service 实现
 *
 * 四层优先级在这里落地，**每一次取值都会带上规则名**：
 *   客户专属价 > 客户等级价 > 产品等级底价 > 最低零售价 > 市场价（兜底）
 *
 * 两个设计上的取舍，改动前先读：
 *   1. 等级价一律现算（折扣率 × 最低零售价），只有 prd_price_level_price 里有行时才用覆盖价。
 *      所以「改等级折扣率，未手工覆盖的产品下次读取自动按新折扣」是自然结果，不需要刷数据。
 *   2. 已停用的等级不参与取价。客户挂着一个停用等级时，直接往下一层走，
 *      而不是报错 —— 停用是管理动作，不能让正在谈的客户报价直接打不开。
 */
@Service
@Validated
@Slf4j
public class ProductPriceServiceImpl implements ProductPriceService {

    @Resource
    private PriceLevelMapper priceLevelMapper;
    @Resource
    private PriceLevelPriceMapper priceLevelPriceMapper;
    @Resource
    private CustomerProductMapper customerProductMapper;
    @Resource
    private CustomerMapper priceCustomerMapper;
    @Resource
    private ProductMapper priceProductMapper;

    // ==================== 对外方法 ====================

    @Override
    public ResolvedPriceRespVO resolvePrice(Long productId, Long customerId) {
        ProductDO product = loadVisibleProduct(productId);
        if (product == null) {
            throw exception(PRICE_RESOLVE_PRODUCT_NOT_EXISTS);
        }
        PriceContext ctx = loadContext(customerId, List.of(productId));
        return doResolve(product, ctx);
    }

    @Override
    public List<ResolvedPriceRespVO> resolvePriceList(Collection<Long> productIds, Long customerId) {
        List<ProductDO> products = loadVisibleProducts(productIds);
        if (products.isEmpty()) {
            return List.of();
        }
        List<Long> ids = products.stream().map(ProductDO::getId).toList();
        PriceContext ctx = loadContext(customerId, ids);
        List<ResolvedPriceRespVO> result = new ArrayList<>(products.size());
        for (ProductDO product : products) {
            result.add(doResolve(product, ctx));
        }
        return result;
    }

    // ==================== 取价主流程 ====================

    /**
     * 按优先级取价
     *
     * 注意这里**不抛「取不到价」的异常**：列表页里一个没填价的产品不应该让整页 500，
     * 返回 RULE_NONE + price = null，由前端标成「待补价格」。
     * 单个产品取价（resolvePrice）走的是另一条入口，产品不可见时直接报错。
     */
    private ResolvedPriceRespVO doResolve(ProductDO product, PriceContext ctx) {
        ResolvedPriceRespVO vo = baseVo(product, ctx);

        // ① 客户专属价：业务员为这个客户单独谈的价，优先级最高
        CustomerProductDO customerProduct = ctx.customerProducts.get(product.getId());
        if (customerProduct != null && customerProduct.getPrice() != null) {
            return fill(vo, customerProduct.getPrice(), RULE_CUSTOMER_PRODUCT, "客户专属价", null, Boolean.TRUE);
        }

        // ② 客户等级价：客户挂的等级 → 覆盖价优先，否则折扣率 × 最低零售价
        if (ctx.customerLevel != null) {
            LevelHit hit = hitLevelPrice(product, ctx.customerLevel, ctx);
            if (hit != null) {
                return fill(vo, hit.price(), RULE_CUSTOMER_LEVEL,
                        "客户等级价（" + ctx.customerLevel.getName() + "）", ctx.customerLevel, hit.override());
            }
        }

        // ③ 产品等级底价：客户没挂等级（或等级价算不出来）时，用默认等级兜底
        if (ctx.defaultLevel != null) {
            LevelHit hit = hitLevelPrice(product, ctx.defaultLevel, ctx);
            if (hit != null) {
                return fill(vo, hit.price(), RULE_PRODUCT_LEVEL,
                        "产品默认等级价（" + ctx.defaultLevel.getName() + "）", ctx.defaultLevel, hit.override());
            }
        }
        // 没有默认等级时退到产品自身的「等级基准价」字段（老数据的兜底）
        if (product.getLevelBasePrice() != null) {
            return fill(vo, product.getLevelBasePrice(), RULE_PRODUCT_LEVEL_BASE, "产品等级基准价", null, Boolean.FALSE);
        }

        // ④ 最低零售价：报价硬下限
        if (product.getMinRetailPrice() != null) {
            return fill(vo, product.getMinRetailPrice(), RULE_MIN_RETAIL, "最低零售价", null, Boolean.FALSE);
        }

        // ⑤ 市场价兜底：连最低零售价都没填，与其返回空价不如给标价，让前端提示「待补价格」
        if (product.getMarketPrice() != null) {
            return fill(vo, product.getMarketPrice(), RULE_MARKET, "市场价（未设置等级价与最低零售价）", null, Boolean.FALSE);
        }
        return fill(vo, null, RULE_NONE, "无可用价格，请先补产品价格", null, Boolean.FALSE);
    }

    /**
     * 某个等级下的价
     *
     * 覆盖价优先；否则 折扣率 × 最低零售价。最低零售价为空时返回 null（算不出来），
     * 让调用方往下一层走，而不是拿 0 当价格。
     */
    private LevelHit hitLevelPrice(ProductDO product, PriceLevelDO level, PriceContext ctx) {
        PriceLevelPriceDO override = ctx.overrides.get(overrideKey(product.getId(), level.getId()));
        if (override != null && override.getPrice() != null) {
            return new LevelHit(override.getPrice(), true);
        }
        if (product.getMinRetailPrice() == null || level.getDiscountRate() == null) {
            return null;
        }
        BigDecimal price = product.getMinRetailPrice()
                .multiply(level.getDiscountRate())
                .setScale(2, RoundingMode.HALF_UP);
        return new LevelHit(price, false);
    }

    // ==================== 上下文装载 ====================

    /**
     * 一次性把取价需要的四份数据查齐
     *
     * 客户、客户等级、默认等级、覆盖价、客户专属价 —— 每个产品都重查一遍的话，
     * 一页 20 个产品就是上百次往返。
     */
    private PriceContext loadContext(Long customerId, Collection<Long> productIds) {
        PriceContext ctx = new PriceContext();
        if (customerId != null) {
            ctx.customer = priceCustomerMapper.selectById(customerId);
            if (ctx.customer != null && ctx.customer.getPriceLevelId() != null) {
                PriceLevelDO level = priceLevelMapper.selectById(ctx.customer.getPriceLevelId());
                // 停用等级不参与取价：往下走到默认等级，别让报价直接失败
                if (level != null && isEnabled(level)) {
                    ctx.customerLevel = level;
                }
            }
        }
        PriceLevelDO defaultLevel = priceLevelMapper.selectDefault();
        if (defaultLevel != null && isEnabled(defaultLevel)) {
            ctx.defaultLevel = defaultLevel;
        }
        Map<String, PriceLevelPriceDO> overrides = new HashMap<>();
        for (PriceLevelPriceDO row : priceLevelPriceMapper.selectListByProductIds(productIds)) {
            overrides.put(overrideKey(row.getProductId(), row.getPriceLevelId()), row);
        }
        ctx.overrides = overrides;
        Map<Long, CustomerProductDO> customerProducts = new HashMap<>();
        if (customerId != null) {
            for (CustomerProductDO row : customerProductMapper.selectListByCustomerAndProducts(customerId, productIds)) {
                customerProducts.put(row.getProductId(), row);
            }
        }
        ctx.customerProducts = customerProducts;
        return ctx;
    }

    // ==================== 小工具 ====================

    private ProductDO loadVisibleProduct(Long productId) {
        if (productId == null) {
            return null;
        }
        List<ProductDO> list = loadVisibleProducts(List.of(productId));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 取「当前租户可见」的产品（本租户私有 + 平台公开）
     *
     * 不能用 selectById：公开产品属于平台租户，普通租户直接查会被租户拦截器过滤掉，
     * 报价就会报「产品不存在」。
     */
    private List<ProductDO> loadVisibleProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> list = TenantUtils.executeIgnore(
                () -> priceProductMapper.selectVisibleByIds(productIds, tenantId));
        // 保持调用方传入的顺序：客户产品库的排序在 SQL 里已经定了，这里不能打乱
        Map<Long, ProductDO> byId = new LinkedHashMap<>();
        list.forEach(product -> byId.putIfAbsent(product.getId(), product));
        List<ProductDO> ordered = new ArrayList<>(byId.size());
        for (Long id : productIds) {
            ProductDO product = byId.get(id);
            if (product != null) {
                ordered.add(product);
            }
        }
        return ordered;
    }

    private static boolean isEnabled(PriceLevelDO level) {
        return level.getStatus() == null || level.getStatus() == PriceLevelDO.STATUS_ENABLED;
    }

    private static String overrideKey(Long productId, Long priceLevelId) {
        return productId + "#" + priceLevelId;
    }

    private static ResolvedPriceRespVO baseVo(ProductDO product, PriceContext ctx) {
        ResolvedPriceRespVO vo = new ResolvedPriceRespVO();
        vo.setProductId(product.getId());
        vo.setProductName(product.getName());
        vo.setMinRetailPrice(product.getMinRetailPrice());
        if (ctx.customer != null) {
            vo.setCustomerId(ctx.customer.getId());
            vo.setCustomerName(ctx.customer.getName());
            vo.setCustomerPriceLevelId(ctx.customer.getPriceLevelId());
        }
        return vo;
    }

    private static ResolvedPriceRespVO fill(ResolvedPriceRespVO vo, BigDecimal price, String ruleCode,
                                            String ruleName, PriceLevelDO level, Boolean override) {
        vo.setPrice(price);
        vo.setRuleCode(ruleCode);
        vo.setRuleName(ruleName);
        if (level != null) {
            vo.setPriceLevelId(level.getId());
            vo.setPriceLevelName(level.getName());
            vo.setDiscountRate(level.getDiscountRate());
        }
        vo.setOverride(override);
        // 「折后价击穿最低零售价」必须让前端能一眼看到：这是报价前最后一道人工闸门
        vo.setBelowMinRetail(price != null && vo.getMinRetailPrice() != null
                && price.compareTo(vo.getMinRetailPrice()) < 0);
        return vo;
    }

    /** 一次取价用的上下文 */
    private static final class PriceContext {
        private CustomerDO customer;
        /** 客户挂的等级（已停用的会被置空） */
        private PriceLevelDO customerLevel;
        /** 租户的默认等级 */
        private PriceLevelDO defaultLevel;
        /** key = productId#priceLevelId */
        private Map<String, PriceLevelPriceDO> overrides = Map.of();
        /** key = productId */
        private Map<Long, CustomerProductDO> customerProducts = Map.of();
    }

    /** 某等级下算出来的价 + 是否来自覆盖价 */
    private record LevelHit(BigDecimal price, boolean override) {
    }

}
