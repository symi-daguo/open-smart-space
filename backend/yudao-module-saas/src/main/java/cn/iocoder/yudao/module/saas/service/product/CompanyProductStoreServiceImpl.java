/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductScopeUpdateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductScopeUpdateRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CustomerProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CustomerProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PRODUCT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ProductPriceErrorCode.*;

/**
 * 公司产品库 Service 实现
 *
 * 复用 prd_product.scope，不新开表：公开产品本来就是「所有租户可见、只有平台可改」，
 * 再建一张 company_product 表只会让同一件事有两个真相。
 */
@Service
@Validated
@Slf4j
public class CompanyProductStoreServiceImpl implements CompanyProductStoreService {

    /** 平台租户：公开产品库的维护方 */
    private static final Long PLATFORM_TENANT_ID = 1L;
    /** 提示里最多列几个客户名 */
    private static final int MAX_NAME_HINT = 5;

    @Resource
    private ProductService companyStoreProductService;
    @Resource
    private ProductMapper companyStoreProductMapper;
    @Resource
    private CustomerProductMapper companyStoreCustomerProductMapper;
    @Resource
    private CustomerMapper companyStoreCustomerMapper;

    // ==================== 查询 ====================

    @Override
    public PageResult<ProductRespVO> getCompanyProductPage(ProductPageReqVO reqVO) {
        // 强制只看公开产品：这个页面的语义就是「公司产品库」，前端传什么 scope 都不影响
        reqVO.setScope(ProductMapper.SCOPE_PUBLIC);
        PageResult<ProductDO> page = companyStoreProductService.getProductPage(reqVO);

        Map<Long, String> categoryNames = companyStoreProductService.getCategoryList().stream()
                .collect(Collectors.toMap(CategoryDO::getId, CategoryDO::getName, (a, b) -> a));
        Map<Long, String> brandNames = companyStoreProductService.getBrandList().stream()
                .collect(Collectors.toMap(BrandDO::getId, BrandDO::getName, (a, b) -> a));
        boolean platformTenant = PLATFORM_TENANT_ID.equals(TenantContextHolder.getTenantId());

        PageResult<ProductRespVO> result = BeanUtils.toBean(page, ProductRespVO.class);
        result.getList().forEach(vo -> {
            vo.setCategoryName(categoryNames.get(vo.getCategoryId()));
            vo.setBrandName(brandNames.get(vo.getBrandId()));
            vo.setScopeName("公开");
            vo.setReadonly(!platformTenant);
            // 公司产品库只做可见性管理，成本价与等级基准价一个字节都不下发：
            // 这个页面的使用者是选品/运营，不需要也不该看到进货价
            vo.setCostPrice(null);
            vo.setLevelBasePrice(null);
        });
        return result;
    }

    // ==================== 批量改可见范围 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductScopeUpdateRespVO updateScope(ProductScopeUpdateReqVO reqVO) {
        List<Long> ids = dedupe(reqVO.getIds());
        if (ids.isEmpty()) {
            throw exception(PRODUCT_SCOPE_IDS_EMPTY);
        }
        Integer scope = reqVO.getScope();
        if (scope == null || (scope != ProductMapper.SCOPE_PRIVATE && scope != ProductMapper.SCOPE_PUBLIC)) {
            throw exception(PRODUCT_SCOPE_INVALID);
        }
        Long tenantId = TenantContextHolder.getTenantId();
        boolean platformTenant = PLATFORM_TENANT_ID.equals(tenantId);
        // 与 ProductServiceImpl.normalizeScope 同一口径：非平台租户不能把产品塞进公共库
        if (scope == ProductMapper.SCOPE_PUBLIC && !platformTenant) {
            throw exception(PRODUCT_SCOPE_PUBLISH_FORBIDDEN);
        }

        Map<Long, ProductDO> products = loadVisibleProducts(ids, tenantId);
        if (products.size() != ids.size()) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        // 公开产品属于平台租户：租户账号看得见但改不了（走了 update 的会改到别人家的数据）
        for (ProductDO product : products.values()) {
            if (!Objects.equals(product.getTenantId(), tenantId)) {
                throw exception(PRODUCT_READONLY_FOR_TENANT);
            }
        }

        List<Long> toUpdate = new ArrayList<>();
        for (Long id : ids) {
            if (!Objects.equals(products.get(id).getScope(), scope)) {
                toUpdate.add(id);
            }
        }
        ProductScopeUpdateRespVO result = new ProductScopeUpdateRespVO();
        result.setUpdated(0);
        result.setSkipped(ids.size() - toUpdate.size());
        if (toUpdate.isEmpty()) {
            return result;
        }
        if (scope == ProductMapper.SCOPE_PRIVATE) {
            validateNoCustomerReference(toUpdate, products);
        }
        companyStoreProductMapper.update(null, new LambdaUpdateWrapper<ProductDO>()
                .set(ProductDO::getScope, scope)
                .in(ProductDO::getId, toUpdate));
        result.setUpdated(toUpdate.size());
        log.info("[updateScope][产品 {} 个改为 scope={}]", toUpdate.size(), scope);
        return result;
    }

    /**
     * 「设为私有时已被客户产品库引用」的拦截
     *
     * 不拦的话，客户清单里会留下一批「产品已不可见」的空行：
     * 客户在小程序里点进去是白屏，业务员只能逐条手动清，还找不到原因。
     * 报错里带上客户名，是为了让人知道该先去找谁。
     */
    private void validateNoCustomerReference(List<Long> productIds, Map<Long, ProductDO> products) {
        List<CustomerProductDO> refs = companyStoreCustomerProductMapper.selectListByProductIds(productIds);
        if (refs.isEmpty()) {
            return;
        }
        Map<Long, Set<Long>> customersByProduct = new LinkedHashMap<>();
        for (CustomerProductDO ref : refs) {
            if (ref.getCustomerId() == null || ref.getProductId() == null) {
                continue;
            }
            customersByProduct.computeIfAbsent(ref.getProductId(), key -> new LinkedHashSet<>())
                    .add(ref.getCustomerId());
        }
        if (customersByProduct.isEmpty()) {
            return;
        }
        Long firstProductId = customersByProduct.keySet().iterator().next();
        Set<Long> customerIds = customersByProduct.get(firstProductId);
        ProductDO product = products.get(firstProductId);
        String productName = product == null ? String.valueOf(firstProductId) : product.getName();
        throw exception(PRODUCT_PRIVATE_REFERENCED, productName, customerIds.size(), joinCustomerNames(customerIds));
    }

    /** 客户名拼接：最多 5 个，多的用「等 N 个」收尾，避免报错文案撑爆一行 */
    private String joinCustomerNames(Set<Long> customerIds) {
        List<CustomerDO> customers = companyStoreCustomerMapper.selectList(new LambdaQueryWrapperX<CustomerDO>()
                .select(CustomerDO::getId, CustomerDO::getName)
                .in(CustomerDO::getId, customerIds));
        String names = customers.stream()
                .map(CustomerDO::getName)
                .filter(Objects::nonNull)
                .limit(MAX_NAME_HINT)
                .collect(Collectors.joining("、"));
        if (names.isEmpty()) {
            return "客户已删除";
        }
        return customerIds.size() > MAX_NAME_HINT ? names + " 等" : names;
    }

    // ==================== 私有方法 ====================

    private static List<Long> dedupe(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    /** 可见产品（本租户 + 公开）；必须关租户拦截器，否则看不到平台公开产品 */
    private Map<Long, ProductDO> loadVisibleProducts(List<Long> ids, Long tenantId) {
        List<ProductDO> products = TenantUtils.executeIgnore(
                () -> companyStoreProductMapper.selectVisibleByIds(ids, tenantId));
        Map<Long, ProductDO> map = new LinkedHashMap<>();
        products.forEach(product -> map.putIfAbsent(product.getId(), product));
        return map;
    }

}
