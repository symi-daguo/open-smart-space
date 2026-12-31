/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.module.saas.controller.admin.product.vo.*;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 产品中心增强：系列、规格行、套餐明细、拼音回填、批量改价
 */
public interface ProductCatalogService {

    // ==================== 系列 ====================

    List<ProductSeriesRespVO> getSeriesList();

    Long createSeries(ProductSeriesSaveReqVO reqVO);

    void updateSeries(ProductSeriesSaveReqVO reqVO);

    void deleteSeries(Long id);

    // ==================== 规格行 ====================

    List<ProductSpecRespVO> getProductSpecs(Long productId);

    Map<Long, List<ProductSpecRespVO>> getSpecsMap(Collection<Long> productIds);

    void replaceProductSpecs(Long productId, List<ProductSpecSaveReqVO> specs);

    // ==================== 套餐明细 ====================

    List<ProductBundleItemRespVO> getBundleItems(Long packageProductId);

    Map<Long, List<ProductBundleItemRespVO>> getBundleItemsMap(Collection<Long> packageProductIds);

    /** 整表替换套餐子项，返回套餐合计价 */
    BigDecimal replaceBundleItems(Long packageProductId, List<ProductBundleItemSaveReqVO> items);

    void clearBundleItems(Long packageProductId);

    // ==================== 批量改价 ====================

    List<ProductPriceLogRespVO> getPriceLogs(Long productId, int limit);

    ProductBulkPriceRespVO bulkPrice(ProductBulkPriceReqVO reqVO, boolean apply, boolean canViewCost);

    // ==================== 拼音 ====================

    /** 回填历史产品拼音（启动时自动执行，幂等） */
    int backfillPinyin();
}