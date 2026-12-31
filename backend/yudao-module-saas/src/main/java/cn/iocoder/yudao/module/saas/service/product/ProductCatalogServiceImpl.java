/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.*;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductBundleItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductPriceChangeLogDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductSeriesDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductSpecDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.*;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ProductCatalogServiceImpl implements ProductCatalogService {

    private static final Long PLATFORM_TENANT_ID = 1L;
    private static final int BULK_MAX_ROWS = 2000;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Resource
    private ProductMapper productMapper;
    @Resource
    private ProductSeriesMapper seriesMapper;
    @Resource
    private ProductSpecMapper specMapper;
    @Resource
    private ProductBundleItemMapper bundleItemMapper;
    @Resource
    private ProductPriceChangeLogMapper priceChangeLogMapper;

    // ==================== 系列 ====================

    @Override
    public List<ProductSeriesRespVO> getSeriesList() {
        List<ProductSeriesDO> list = seriesMapper.selectListOrdered();
        Map<Long, Long> counts = new HashMap<>();
        Map<Long, Long> childCounts = new HashMap<>();
        for (ProductSeriesDO series : list) {
            counts.put(series.getId(), countOrZero(productMapper.selectCount(ProductDO::getSeriesId, series.getId())));
            long pid = series.getParentId() == null ? 0L : series.getParentId();
            if (pid > 0) {
                childCounts.merge(pid, 1L, Long::sum);
            }
        }
        return list.stream().map(series -> {
            ProductSeriesRespVO vo = BeanUtils.toBean(series, ProductSeriesRespVO.class);
            vo.setProductCount(counts.getOrDefault(series.getId(), 0L));
            vo.setChildCount(childCounts.getOrDefault(series.getId(), 0L));
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSeries(ProductSeriesSaveReqVO reqVO) {
        normalizeSeries(reqVO);
        validateSeriesParent(reqVO.getId(), reqVO.getParentId());
        validateSeriesNameUnique(reqVO);
        ProductSeriesDO entity = BeanUtils.toBean(reqVO, ProductSeriesDO.class);
        entity.setId(null);
        seriesMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeries(ProductSeriesSaveReqVO reqVO) {
        ProductSeriesDO existing = reqVO.getId() == null ? null : seriesMapper.selectById(reqVO.getId());
        if (existing == null) {
            throw exception(PRODUCT_SERIES_NOT_EXISTS);
        }
        normalizeSeries(reqVO);
        Long parentId = reqVO.getParentId() == null ? 0L : reqVO.getParentId();
        if (Objects.equals(parentId, reqVO.getId())) {
            throw exception(PRODUCT_SERIES_PARENT_INVALID);
        }
        validateSeriesParent(reqVO.getId(), parentId);
        validateSeriesNameUnique(reqVO);
        ProductSeriesDO update = BeanUtils.toBean(reqVO, ProductSeriesDO.class);
        seriesMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSeries(Long id) {
        ProductSeriesDO existing = id == null ? null : seriesMapper.selectById(id);
        if (existing == null) {
            throw exception(PRODUCT_SERIES_NOT_EXISTS);
        }
        long children = countOrZero(seriesMapper.selectCount(ProductSeriesDO::getParentId, id));
        if (children > 0) {
            throw exception(PRODUCT_SERIES_HAS_CHILDREN);
        }
        long products = countOrZero(productMapper.selectCount(ProductDO::getSeriesId, id));
        if (products > 0) {
            throw exception(PRODUCT_SERIES_IN_USE, products);
        }
        seriesMapper.deleteById(id);
    }

    private void normalizeSeries(ProductSeriesSaveReqVO reqVO) {
        reqVO.setName(reqVO.getName() == null ? null : reqVO.getName().trim());
        if (reqVO.getParentId() == null) {
            reqVO.setParentId(0L);
        }
        if (reqVO.getSort() == null) {
            reqVO.setSort(0);
        }
        if (reqVO.getStatus() == null) {
            reqVO.setStatus(0);
        }
    }

    private void validateSeriesParent(Long selfId, Long parentId) {
        if (parentId == null || parentId == 0L) {
            return;
        }
        ProductSeriesDO parent = seriesMapper.selectById(parentId);
        if (parent == null) {
            throw exception(PRODUCT_SERIES_NOT_EXISTS);
        }
        // 防止把父系列挂到自己的后代下形成环
        Long cursor = parent.getParentId();
        Set<Long> visited = new HashSet<>();
        while (cursor != null && cursor != 0L && visited.add(cursor)) {
            if (Objects.equals(cursor, selfId)) {
                throw exception(PRODUCT_SERIES_PARENT_INVALID);
            }
            ProductSeriesDO node = seriesMapper.selectById(cursor);
            cursor = node == null ? null : node.getParentId();
        }
    }

    private void validateSeriesNameUnique(ProductSeriesSaveReqVO reqVO) {
        Long parentId = reqVO.getParentId() == null ? 0L : reqVO.getParentId();
        List<ProductSeriesDO> siblings = seriesMapper.selectListOrdered();
        boolean duplicate = siblings.stream().anyMatch(s ->
                Objects.equals(s.getParentId() == null ? 0L : s.getParentId(), parentId)
                        && Objects.equals(s.getName(), reqVO.getName())
                        && !Objects.equals(s.getId(), reqVO.getId()));
        if (duplicate) {
            throw exception(PRODUCT_SERIES_NAME_DUPLICATE);
        }
    }

    // ==================== 规格行 ====================

    @Override
    public List<ProductSpecRespVO> getProductSpecs(Long productId) {
        return BeanUtils.toBean(specMapper.selectListByProductId(productId), ProductSpecRespVO.class);
    }

    @Override
    public Map<Long, List<ProductSpecRespVO>> getSpecsMap(Collection<Long> productIds) {
        if (CollUtil.isEmpty(productIds)) {
            return Collections.emptyMap();
        }
        return specMapper.selectListByProductIds(productIds).stream()
                .map(s -> BeanUtils.toBean(s, ProductSpecRespVO.class))
                .collect(Collectors.groupingBy(ProductSpecRespVO::getProductId, LinkedHashMap::new, Collectors.toList()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceProductSpecs(Long productId, List<ProductSpecSaveReqVO> specs) {
        if (specs == null) {
            return;
        }
        if (specs.size() > 100) {
            throw exception(PRODUCT_SPEC_TOO_MANY);
        }
        Set<String> seen = new HashSet<>();
        for (ProductSpecSaveReqVO spec : specs) {
            String name = spec.getSpecName() == null ? "" : spec.getSpecName().trim();
            if (name.isEmpty()) {
                throw exception(PRODUCT_SPEC_NAME_EMPTY);
            }
            if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                throw exception(PRODUCT_SPEC_DUPLICATE, name);
            }
        }
        specMapper.deleteByProductId(productId);
        int idx = 0;
        for (ProductSpecSaveReqVO spec : specs) {
            ProductSpecDO entity = new ProductSpecDO();
            entity.setProductId(productId);
            entity.setSpecName(spec.getSpecName().trim());
            entity.setSpecValue(spec.getSpecValue() == null ? null : spec.getSpecValue().trim());
            entity.setUnit(spec.getUnit() == null ? null : spec.getUnit().trim());
            entity.setSort(spec.getSort() == null ? idx : spec.getSort());
            specMapper.insert(entity);
            idx++;
        }
    }

    // ==================== 套餐明细 ====================

    @Override
    public List<ProductBundleItemRespVO> getBundleItems(Long packageProductId) {
        return buildBundleResp(bundleItemMapper.selectListByPackageId(packageProductId));
    }

    @Override
    public Map<Long, List<ProductBundleItemRespVO>> getBundleItemsMap(Collection<Long> packageProductIds) {
        if (CollUtil.isEmpty(packageProductIds)) {
            return Collections.emptyMap();
        }
        List<ProductBundleItemDO> items = bundleItemMapper.selectListByPackageIds(packageProductIds);
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyMap();
        }
        Map<Long, ProductDO> childMap = loadBundleChildren(items);
        Map<Long, List<ProductBundleItemRespVO>> grouped = new LinkedHashMap<>();
        for (ProductBundleItemDO item : items) {
            ProductBundleItemRespVO vo = toBundleResp(item, childMap.get(item.getItemProductId()));
            grouped.computeIfAbsent(item.getPackageProductId(), k -> new ArrayList<>()).add(vo);
        }
        return grouped;
    }

    private Map<Long, ProductDO> loadBundleChildren(List<ProductBundleItemDO> items) {
        Set<Long> childIds = items.stream().map(ProductBundleItemDO::getItemProductId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Long tenantId = TenantContextHolder.getTenantId();
        return TenantUtils.executeIgnore(
                        () -> productMapper.selectVisibleByIds(childIds, tenantId)).stream()
                .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
    }

    private List<ProductBundleItemRespVO> buildBundleResp(List<ProductBundleItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            return new ArrayList<>();
        }
        Map<Long, ProductDO> childMap = loadBundleChildren(items);
        List<ProductBundleItemRespVO> result = new ArrayList<>(items.size());
        for (ProductBundleItemDO item : items) {
            result.add(toBundleResp(item, childMap.get(item.getItemProductId())));
        }
        return result;
    }

    private ProductBundleItemRespVO toBundleResp(ProductBundleItemDO item, ProductDO child) {
        ProductBundleItemRespVO vo = new ProductBundleItemRespVO();
        vo.setId(item.getId());
        vo.setItemProductId(item.getItemProductId());
        vo.setQuantity(item.getQuantity());
        vo.setDiscountRate(item.getDiscountRate());
        vo.setSort(item.getSort());
        if (child != null) {
            vo.setItemName(child.getName());
            vo.setItemModel(child.getModel());
            vo.setItemImageUrl(child.getImageUrl());
            vo.setItemStatus(child.getStatus());
            vo.setItemMarketPrice(child.getMarketPrice());
        }
        vo.setSubtotal(calcSubtotal(child == null ? null : child.getMarketPrice(), item.getQuantity(), item.getDiscountRate()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BigDecimal replaceBundleItems(Long packageProductId, List<ProductBundleItemSaveReqVO> items) {
        if (items == null || items.isEmpty()) {
            clearBundleItems(packageProductId);
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (items.size() > 100) {
            throw exception(PRODUCT_BUNDLE_ITEM_INVALID, "子项不能超过 100 条");
        }
        Set<Long> seen = new HashSet<>();
        Set<Long> childIds = new LinkedHashSet<>();
        for (ProductBundleItemSaveReqVO item : items) {
            if (item.getItemProductId() == null) {
                throw exception(PRODUCT_BUNDLE_ITEM_INVALID, "子产品不能为空");
            }
            if (Objects.equals(item.getItemProductId(), packageProductId)) {
                throw exception(PRODUCT_BUNDLE_SELF_REF);
            }
            if (!seen.add(item.getItemProductId())) {
                throw exception(PRODUCT_BUNDLE_ITEM_DUPLICATE, String.valueOf(item.getItemProductId()));
            }
            if (item.getQuantity() == null || item.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw exception(PRODUCT_BUNDLE_ITEM_INVALID, "数量必须大于 0");
            }
            BigDecimal rate = item.getDiscountRate() == null ? HUNDRED : item.getDiscountRate();
            if (rate.compareTo(BigDecimal.ZERO) <= 0 || rate.compareTo(HUNDRED) > 0) {
                throw exception(PRODUCT_BUNDLE_ITEM_INVALID, "折扣率必须在 0.01 到 100 之间");
            }
            childIds.add(item.getItemProductId());
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> children = TenantUtils.executeIgnore(
                () -> productMapper.selectVisibleByIds(childIds, tenantId));
        Map<Long, ProductDO> childMap = children.stream()
                .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
        for (ProductBundleItemSaveReqVO item : items) {
            ProductDO child = childMap.get(item.getItemProductId());
            if (child == null) {
                throw exception(PRODUCT_BUNDLE_ITEM_INVALID, "子产品不存在或不可见：" + item.getItemProductId());
            }
            if (Boolean.TRUE.equals(child.getIsPackage())) {
                throw exception(PRODUCT_BUNDLE_ITEM_INVALID, "套餐不能嵌套套餐：" + child.getName());
            }
        }
        bundleItemMapper.deleteByPackageId(packageProductId);
        BigDecimal total = BigDecimal.ZERO;
        int idx = 0;
        for (ProductBundleItemSaveReqVO item : items) {
            ProductBundleItemDO entity = new ProductBundleItemDO();
            entity.setPackageProductId(packageProductId);
            entity.setItemProductId(item.getItemProductId());
            entity.setQuantity(item.getQuantity());
            entity.setDiscountRate(item.getDiscountRate() == null ? HUNDRED : item.getDiscountRate());
            entity.setSort(item.getSort() == null ? idx : item.getSort());
            bundleItemMapper.insert(entity);
            ProductDO child = childMap.get(item.getItemProductId());
            BigDecimal subtotal = calcSubtotal(child.getMarketPrice(), entity.getQuantity(), entity.getDiscountRate());
            if (subtotal != null) {
                total = total.add(subtotal);
            }
            idx++;
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clearBundleItems(Long packageProductId) {
        bundleItemMapper.deleteByPackageId(packageProductId);
    }

    private static BigDecimal calcSubtotal(BigDecimal marketPrice, BigDecimal quantity, BigDecimal discountRate) {
        BigDecimal qty = quantity == null ? BigDecimal.ONE : quantity;
        BigDecimal rate = discountRate == null ? HUNDRED : discountRate;
        BigDecimal price = marketPrice == null ? BigDecimal.ZERO : marketPrice;
        return price.multiply(qty).multiply(rate)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    // ==================== 批量改价 ====================

    @Override
    public List<ProductPriceLogRespVO> getPriceLogs(Long productId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return BeanUtils.toBean(priceChangeLogMapper.selectListByProductId(productId, safeLimit), ProductPriceLogRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductBulkPriceRespVO bulkPrice(ProductBulkPriceReqVO reqVO, boolean apply, boolean canViewCost) {
        String field = normalizePriceField(reqVO.getPriceField());
        String mode = reqVO.getMode() == null ? "" : reqVO.getMode().trim().toLowerCase(Locale.ROOT);
        if (!Set.of("fixed", "percent", "delta").contains(mode)) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "调整方式只支持 fixed / percent / delta");
        }
        if (reqVO.getValue() == null) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "调整值不能为空");
        }
        if ("costPrice".equals(field) && !canViewCost) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "无权修改成本价");
        }
        if ("fixed".equals(mode) && reqVO.getValue().compareTo(BigDecimal.ZERO) < 0) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "目标价不能为负数");
        }
        if ("percent".equals(mode) && reqVO.getValue().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "比例必须大于 0");
        }

        boolean hasIds = CollUtil.isNotEmpty(reqVO.getIds());
        boolean hasFilter = StrHasText(reqVO.getKeyword()) || reqVO.getCategoryId() != null
                || reqVO.getBrandId() != null || reqVO.getSeriesId() != null;
        if (!hasIds && !hasFilter && reqVO.getStatus() == null) {
            throw exception(PRODUCT_BULK_SCOPE_REQUIRED);
        }
        if (!hasIds && !hasFilter) {
            throw exception(PRODUCT_BULK_SCOPE_REQUIRED);
        }

        List<ProductDO> products = selectBulkCandidates(reqVO);
        Long currentTenant = TenantContextHolder.getTenantId();
        boolean platformTenant = PLATFORM_TENANT_ID.equals(currentTenant);

        ProductBulkPriceRespVO resp = new ProductBulkPriceRespVO();
        resp.setPreview(!apply);
        List<ProductBulkPriceRespVO.Row> rows = new ArrayList<>();
        int validCount = 0;
        int blockedCount = 0;
        for (ProductDO product : products) {
            ProductBulkPriceRespVO.Row row = new ProductBulkPriceRespVO.Row();
            row.setProductId(product.getId());
            row.setProductName(product.getName());
            row.setModel(product.getModel());
            row.setPriceField(field);
            BigDecimal oldValue = readPrice(product, field);
            row.setOldValue(oldValue);
            BigDecimal newValue = null;
            String reason = null;
            try {
                newValue = calcNewPrice(oldValue, mode, reqVO.getValue());
            } catch (IllegalArgumentException ex) {
                reason = ex.getMessage();
            }
            row.setNewValue(newValue);
            if (reason == null && Integer.valueOf(2).equals(product.getScope()) && !platformTenant) {
                reason = "公共产品库的产品只读";
            }
            if (reason == null && newValue.compareTo(BigDecimal.ZERO) < 0) {
                reason = "调整后价格不能为负数";
            }
            if (reason == null) {
                BigDecimal cost = "costPrice".equals(field) ? newValue : product.getCostPrice();
                BigDecimal market = "marketPrice".equals(field) ? newValue : product.getMarketPrice();
                BigDecimal minRetail = "minRetailPrice".equals(field) ? newValue : product.getMinRetailPrice();
                ErrorCode violated = ProductPriceValidator.violate(cost, market, minRetail);
                if (violated != null) {
                    reason = priceViolationMessage(violated);
                }
            }
            row.setValid(reason == null);
            row.setReason(reason);
            if (reason == null) {
                validCount++;
            } else {
                blockedCount++;
            }
            rows.add(row);
        }
        resp.setRows(rows);
        resp.setTotal(products.size());
        resp.setValidCount(validCount);
        resp.setBlockedCount(blockedCount);

        if (!apply) {
            resp.setAppliedCount(0);
            return resp;
        }
        if (validCount == 0) {
            throw exception(PRODUCT_BULK_PRICE_NO_VALID);
        }
        if (products.size() > BULK_MAX_ROWS) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "单次最多处理 " + BULK_MAX_ROWS + " 个产品");
        }
        String batchId = "BP" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
        String operator = SecurityFrameworkUtils.getLoginUserId() == null
                ? "system" : String.valueOf(SecurityFrameworkUtils.getLoginUserId());
        int applied = 0;
        for (ProductBulkPriceRespVO.Row row : rows) {
            if (!Boolean.TRUE.equals(row.getValid())) {
                continue;
            }
            updatePrice(row.getProductId(), field, row.getNewValue());
            ProductPriceChangeLogDO logDO = new ProductPriceChangeLogDO();
            logDO.setBatchId(batchId);
            logDO.setProductId(row.getProductId());
            logDO.setProductName(row.getProductName());
            logDO.setPriceField(field);
            logDO.setOldValue(row.getOldValue());
            logDO.setNewValue(row.getNewValue());
            logDO.setAdjustMode(mode);
            logDO.setAdjustValue(reqVO.getValue());
            logDO.setOperator(operator);
            logDO.setRemark(reqVO.getRemark());
            priceChangeLogMapper.insert(logDO);
            applied++;
        }
        resp.setBatchId(batchId);
        resp.setAppliedCount(applied);
        return resp;
    }

    private List<ProductDO> selectBulkCandidates(ProductBulkPriceReqVO reqVO) {
        LambdaQueryWrapperX<ProductDO> wrapper = new LambdaQueryWrapperX<>();
        if (CollUtil.isNotEmpty(reqVO.getIds())) {
            wrapper.in(ProductDO::getId, reqVO.getIds());
        } else {
            if (StrHasText(reqVO.getKeyword())) {
                String kw = "%" + reqVO.getKeyword().trim().toLowerCase(Locale.ROOT) + "%";
                wrapper.and(w -> w.apply("LOWER(name) LIKE {0}", kw)
                        .or().apply("LOWER(model) LIKE {0}", kw)
                        .or().apply("LOWER(barcode) LIKE {0}", kw)
                        .or().apply("LOWER(COALESCE(pinyin, '')) LIKE {0}", kw)
                        .or().apply("LOWER(COALESCE(pinyin_abbr, '')) LIKE {0}", kw));
            }
            wrapper.eqIfPresent(ProductDO::getCategoryId, reqVO.getCategoryId())
                    .eqIfPresent(ProductDO::getBrandId, reqVO.getBrandId())
                    .eqIfPresent(ProductDO::getSeriesId, reqVO.getSeriesId());
        }
        wrapper.eqIfPresent(ProductDO::getStatus, reqVO.getStatus())
                .orderByAsc(ProductDO::getId)
                .last("LIMIT " + (BULK_MAX_ROWS + 1));
        Long tenantId = TenantContextHolder.getTenantId();
        productMapper.withVisibleScope(wrapper, tenantId, null);
        List<ProductDO> list = TenantUtils.executeIgnore(() -> productMapper.selectList(wrapper));
        if (list.size() > BULK_MAX_ROWS) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "匹配产品超过 " + BULK_MAX_ROWS + " 个，请缩小范围");
        }
        return list;
    }

    private static String normalizePriceField(String field) {
        if (field == null) {
            throw exception(PRODUCT_BULK_PRICE_INVALID, "改价字段不能为空");
        }
        return switch (field.trim()) {
            case "marketPrice", "minRetailPrice", "levelBasePrice", "costPrice" -> field.trim();
            default -> throw exception(PRODUCT_BULK_PRICE_INVALID, "不支持的改价字段：" + field);
        };
    }

    private static BigDecimal readPrice(ProductDO product, String field) {
        return switch (field) {
            case "marketPrice" -> product.getMarketPrice();
            case "minRetailPrice" -> product.getMinRetailPrice();
            case "levelBasePrice" -> product.getLevelBasePrice();
            case "costPrice" -> product.getCostPrice();
            default -> null;
        };
    }

    private static BigDecimal calcNewPrice(BigDecimal oldValue, String mode, BigDecimal adjust) {
        if ("fixed".equals(mode)) {
            return adjust.setScale(2, RoundingMode.HALF_UP);
        }
        if (oldValue == null) {
            throw new IllegalArgumentException("原价为空，无法按比例或增减调整");
        }
        if ("percent".equals(mode)) {
            return oldValue.multiply(adjust).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        }
        return oldValue.add(adjust).setScale(2, RoundingMode.HALF_UP);
    }

    private static String priceViolationMessage(ErrorCode code) {
        if (code == PRODUCT_COST_ABOVE_MARKET) {
            return "成本价不能高于市场价";
        }
        if (code == PRODUCT_MIN_RETAIL_BELOW_COST) {
            return "最低零售价不能低于成本价";
        }
        if (code == PRODUCT_MIN_RETAIL_ABOVE_MARKET) {
            return "最低零售价不能高于市场价";
        }
        return "价格校验未通过";
    }

    private void updatePrice(Long productId, String field, BigDecimal value) {
        LambdaUpdateWrapper<ProductDO> update = new LambdaUpdateWrapper<ProductDO>().eq(ProductDO::getId, productId);
        switch (field) {
            case "marketPrice" -> update.set(ProductDO::getMarketPrice, value);
            case "minRetailPrice" -> update.set(ProductDO::getMinRetailPrice, value);
            case "levelBasePrice" -> update.set(ProductDO::getLevelBasePrice, value);
            case "costPrice" -> update.set(ProductDO::getCostPrice, value);
            default -> {
            }
        }
        productMapper.update(null, update);
    }

    // ==================== 拼音 ====================

    @Override
    public int backfillPinyin() {
        return TenantUtils.executeIgnore(() -> {
            List<ProductDO> missing = productMapper.selectList(
                    new LambdaQueryWrapperX<ProductDO>()
                            .and(w -> w.isNull(ProductDO::getPinyin).or().isNull(ProductDO::getPinyinAbbr))
                            .last("LIMIT 5000"));
            int updated = 0;
            for (ProductDO product : missing) {
                String[] py = ProductPinyinUtils.parse(product.getName());
                productMapper.update(null, new LambdaUpdateWrapper<ProductDO>()
                        .eq(ProductDO::getId, product.getId())
                        .set(ProductDO::getPinyin, py[0])
                        .set(ProductDO::getPinyinAbbr, py[1]));
                updated++;
            }
            if (updated > 0) {
                log.info("[backfillPinyin] filled {} products", updated);
            }
            return updated;
        });
    }

    private static boolean StrHasText(String value) {
        return value != null && !value.isBlank();
    }

    private static long countOrZero(Long value) {
        return value == null ? 0L : value;
    }
}