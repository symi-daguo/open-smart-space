/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductImportReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductImportRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ResolvedPriceRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CustomerProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CustomerProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PRODUCT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ProductPriceErrorCode.*;

/**
 * 客户产品库 Service 实现
 */
@Service
@Validated
@Slf4j
public class CustomerProductServiceImpl implements CustomerProductService {

    /** 单次导入上限：再多就不是「挑几个产品给这个客户」了，应该走产品库整体策略 */
    private static final int MAX_IMPORT_SIZE = 500;
    /** 关键字搜产品时的上限，防止一次把 1.2 万 SKU 全捞回来当过滤集 */
    private static final int KEYWORD_SEARCH_LIMIT = 500;
    /** 导入弹窗候选列表的默认/最大条数 */
    private static final int CANDIDATE_DEFAULT_LIMIT = 200;
    private static final int CANDIDATE_MAX_LIMIT = 500;

    @Resource
    private CustomerProductMapper customerProductMapper;
    @Resource
    private ProductMapper customerStoreProductMapper;
    @Resource
    private CustomerMapper customerStoreCustomerMapper;
    @Resource
    private ProductService customerStoreProductService;
    @Resource
    private ProductPriceService productPriceService;

    // ==================== 查询 ====================

    @Override
    public CustomerProductPageRespVO getCustomerProductPage(CustomerProductPageReqVO reqVO) {
        Long customerId = requireCustomer(reqVO.getCustomerId());
        Long rowCount = customerProductMapper.selectCountByCustomerId(customerId);
        if (rowCount == null || rowCount == 0) {
            // 还没建清单 → 回落到公司产品库，并明确告诉前端「这是回落」
            return fallbackToCompanyStore(reqVO, customerId);
        }

        Collection<Long> keywordProductIds = null;
        if (reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank()) {
            keywordProductIds = searchVisibleProductIds(reqVO.getKeyword());
        }
        PageResult<CustomerProductDO> page = customerProductMapper.selectPageByCustomer(reqVO, keywordProductIds);

        List<Long> productIds = page.getList().stream().map(CustomerProductDO::getProductId).toList();
        Map<Long, ProductDO> products = loadVisibleProducts(productIds);
        Map<Long, ResolvedPriceRespVO> prices = resolveMap(productIds, customerId);

        List<CustomerProductRespVO> list = new ArrayList<>(page.getList().size());
        for (CustomerProductDO row : page.getList()) {
            list.add(buildVo(row, products.get(row.getProductId()), prices.get(row.getProductId()), "CUSTOMER"));
        }
        CustomerProductPageRespVO result = new CustomerProductPageRespVO();
        result.setFallback(Boolean.FALSE);
        result.setTotal(page.getTotal());
        result.setList(list);
        return result;
    }

    /**
     * 回落到公司产品库（scope = 2）
     *
     * 直接复用 ProductService 的分页：可见性条件（本租户 OR 公开）只有那一处维护，
     * 这里再写一份迟早会不一致。
     */
    private CustomerProductPageRespVO fallbackToCompanyStore(CustomerProductPageReqVO reqVO, Long customerId) {
        ProductPageReqVO productReq = new ProductPageReqVO();
        productReq.setPageNo(reqVO.getPageNo());
        productReq.setPageSize(reqVO.getPageSize());
        productReq.setName(reqVO.getKeyword());
        productReq.setScope(ProductMapper.SCOPE_PUBLIC);
        PageResult<ProductDO> page = customerStoreProductService.getProductPage(productReq);

        List<Long> productIds = page.getList().stream().map(ProductDO::getId).toList();
        Map<Long, ResolvedPriceRespVO> prices = resolveMap(productIds, customerId);
        List<CustomerProductRespVO> list = new ArrayList<>(page.getList().size());
        for (ProductDO product : page.getList()) {
            list.add(buildVo(null, product, prices.get(product.getId()), "COMPANY"));
        }
        CustomerProductPageRespVO result = new CustomerProductPageRespVO();
        result.setFallback(Boolean.TRUE);
        result.setTotal(page.getTotal());
        result.setList(list);
        return result;
    }

    @Override
    public List<CustomerProductRespVO> getCompanyCandidates(Long customerId, String keyword, Integer limit) {
        Long cid = requireCustomer(customerId);
        int safeLimit = limit == null || limit < 1 ? CANDIDATE_DEFAULT_LIMIT : Math.min(limit, CANDIDATE_MAX_LIMIT);
        Long tenantId = TenantContextHolder.getTenantId();
        // 只取公司产品库（scope = 2）：客户产品库的导入来源就是它
        List<ProductDO> products = TenantUtils.executeIgnore(
                () -> customerStoreProductMapper.selectListByStatus(null, tenantId, keyword, safeLimit));
        List<ProductDO> publics = products.stream()
                .filter(product -> Integer.valueOf(ProductMapper.SCOPE_PUBLIC).equals(product.getScope()))
                .toList();
        if (publics.isEmpty()) {
            return List.of();
        }
        Set<Long> existing = customerProductMapper
                .selectListByCustomerAndProducts(cid, publics.stream().map(ProductDO::getId).toList())
                .stream().map(CustomerProductDO::getProductId).collect(Collectors.toSet());
        List<Long> ids = publics.stream().map(ProductDO::getId).filter(id -> !existing.contains(id)).toList();
        Map<Long, ResolvedPriceRespVO> prices = resolveMap(ids, cid);
        List<CustomerProductRespVO> result = new ArrayList<>(ids.size());
        for (ProductDO product : publics) {
            if (existing.contains(product.getId())) {
                continue;
            }
            result.add(buildVo(null, product, prices.get(product.getId()), "COMPANY"));
        }
        return result;
    }

    // ==================== 维护 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCustomerProduct(CustomerProductSaveReqVO reqVO) {
        Long customerId = requireCustomer(reqVO.getCustomerId());
        if (reqVO.getProductId() == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        ProductDO product = loadVisibleProducts(List.of(reqVO.getProductId())).get(reqVO.getProductId());
        if (product == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        validatePrice(reqVO.getPrice());
        CustomerProductDO existing = customerProductMapper.selectByCustomerAndProduct(customerId, reqVO.getProductId());
        if (existing != null) {
            throw exception(CUSTOMER_PRODUCT_DUPLICATE, product.getName());
        }

        CustomerProductDO row = new CustomerProductDO();
        row.setCustomerId(customerId);
        row.setProductId(reqVO.getProductId());
        row.setPrice(reqVO.getPrice());
        row.setRecommended(Boolean.TRUE.equals(reqVO.getRecommended()));
        row.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        row.setRemark(reqVO.getRemark());
        customerProductMapper.insert(row);
        return row.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCustomerProduct(CustomerProductSaveReqVO reqVO) {
        CustomerProductDO existing = validateExists(reqVO.getId());
        validatePrice(reqVO.getPrice());
        // 客户与产品都不允许改：换产品等于删了重建，前端应走「删除 + 新增」，
        // 否则唯一索引一撞就是一条看不懂的 500
        CustomerProductDO updateObj = new CustomerProductDO();
        updateObj.setId(existing.getId());
        updateObj.setPrice(reqVO.getPrice());
        updateObj.setRecommended(reqVO.getRecommended());
        updateObj.setSort(reqVO.getSort());
        updateObj.setRemark(reqVO.getRemark());
        customerProductMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCustomerProduct(Long id) {
        validateExists(id);
        customerProductMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCustomerProductList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        customerProductMapper.deleteByIds(ids);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerProductImportRespVO importFromCompany(CustomerProductImportReqVO reqVO) {
        Long customerId = requireCustomer(reqVO.getCustomerId());
        Set<Long> wanted = new LinkedHashSet<>();
        if (reqVO.getProductIds() != null) {
            reqVO.getProductIds().stream().filter(Objects::nonNull).forEach(wanted::add);
        }
        if (wanted.isEmpty()) {
            throw exception(CUSTOMER_PRODUCT_IMPORT_EMPTY);
        }
        if (wanted.size() > MAX_IMPORT_SIZE) {
            throw exception(CUSTOMER_PRODUCT_IMPORT_TOO_MANY, MAX_IMPORT_SIZE);
        }

        List<Long> ids = new ArrayList<>(wanted);
        Map<Long, ProductDO> products = loadVisibleProducts(ids);
        if (products.size() != ids.size()) {
            // 有产品被删了或当前租户看不见：宁可直接报错，也不要静默少导几个
            throw exception(CUSTOMER_NOT_EXISTS_FOR_STORE);
        }

        Set<Long> existing = customerProductMapper.selectListByCustomerAndProducts(customerId, ids)
                .stream().map(CustomerProductDO::getProductId).collect(Collectors.toSet());
        int imported = 0;
        int index = 0;
        for (Long productId : ids) {
            index++;
            if (existing.contains(productId)) {
                continue;
            }
            CustomerProductDO row = new CustomerProductDO();
            row.setCustomerId(customerId);
            row.setProductId(productId);
            // 导入不带专属价：先按等级价跑起来，需要单独谈价的再逐条改
            row.setPrice(null);
            row.setRecommended(Boolean.FALSE);
            row.setSort(index);
            customerProductMapper.insert(row);
            imported++;
        }
        CustomerProductImportRespVO result = new CustomerProductImportRespVO();
        result.setImported(imported);
        result.setSkipped(ids.size() - imported);
        result.setTotal(ids.size());
        log.info("[importFromCompany][客户 {} 导入公司产品 {} 个，新增 {}，跳过 {}]",
                customerId, ids.size(), imported, ids.size() - imported);
        return result;
    }

    // ==================== 私有方法 ====================

    private CustomerProductDO validateExists(Long id) {
        CustomerProductDO row = id == null ? null : customerProductMapper.selectById(id);
        if (row == null) {
            throw exception(CUSTOMER_PRODUCT_NOT_EXISTS);
        }
        return row;
    }

    private Long requireCustomer(Long customerId) {
        if (customerId == null) {
            throw exception(CUSTOMER_PRODUCT_CUSTOMER_REQUIRED);
        }
        CustomerDO customer = customerStoreCustomerMapper.selectById(customerId);
        if (customer == null) {
            throw exception(CUSTOMER_NOT_EXISTS_FOR_STORE);
        }
        return customerId;
    }

    private void validatePrice(BigDecimal price) {
        if (price != null && price.signum() < 0) {
            throw exception(CUSTOMER_PRODUCT_PRICE_INVALID);
        }
    }

    /** 关键字 → 可见产品 id 集合（客户清单里的产品也可能是平台公开产品，所以要带可见性条件） */
    private Collection<Long> searchVisibleProductIds(String keyword) {
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> products = TenantUtils.executeIgnore(
                () -> customerStoreProductMapper.selectListByStatus(null, tenantId, keyword, KEYWORD_SEARCH_LIMIT));
        return products.stream().map(ProductDO::getId).toList();
    }

    /** 取可见产品（本租户私有 + 平台公开），返回 productId → 产品 */
    private Map<Long, ProductDO> loadVisibleProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> products = TenantUtils.executeIgnore(
                () -> customerStoreProductMapper.selectVisibleByIds(productIds, tenantId));
        Map<Long, ProductDO> map = new LinkedHashMap<>();
        products.forEach(product -> map.putIfAbsent(product.getId(), product));
        return map;
    }

    private Map<Long, ResolvedPriceRespVO> resolveMap(Collection<Long> productIds, Long customerId) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        return productPriceService.resolvePriceList(productIds, customerId).stream()
                .collect(Collectors.toMap(ResolvedPriceRespVO::getProductId, Function.identity(), (a, b) -> a));
    }

    private CustomerProductRespVO buildVo(CustomerProductDO row, ProductDO product,
                                          ResolvedPriceRespVO price, String source) {
        CustomerProductRespVO vo = new CustomerProductRespVO();
        if (row != null) {
            vo.setId(row.getId());
            vo.setCustomerId(row.getCustomerId());
            vo.setPrice(row.getPrice());
            vo.setRecommended(row.getRecommended());
            vo.setSort(row.getSort());
            vo.setRemark(row.getRemark());
            vo.setCreateTime(row.getCreateTime());
            vo.setProductId(row.getProductId());
        }
        if (product != null) {
            vo.setProductId(product.getId());
            vo.setProductName(product.getName());
            vo.setProductModel(product.getModel());
            vo.setProductUnit(product.getUnit());
            vo.setImageUrl(product.getImageUrl());
            vo.setMarketPrice(product.getMarketPrice());
            vo.setMinRetailPrice(product.getMinRetailPrice());
        }
        if (price != null) {
            vo.setEffectivePrice(price.getPrice());
            vo.setEffectiveRule(price.getRuleCode());
            vo.setEffectiveRuleName(price.getRuleName());
            if (vo.getMinRetailPrice() == null) {
                vo.setMinRetailPrice(price.getMinRetailPrice());
            }
        }
        vo.setSource(source);
        return vo;
    }

}
