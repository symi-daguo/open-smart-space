/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSnLogDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.SaasBrandMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CategoryMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSnLogMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeItemMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 产品 Service 实现
 *
 * 这个类最核心的不是 CRUD，而是四层价格的合法性校验。
 * 报价模块会直接依赖 minRetailPrice 做硬下限，所以这里必须拦住脏价格。
 */
@Service
@Validated
@Slf4j
public class ProductServiceImpl implements ProductService {

    /** 平台租户：公共产品库的维护方，只有它能创建/修改「公开」产品 */
    private static final Long PLATFORM_TENANT_ID = 1L;

    /**
     * 归一化可见范围并做权限校验
     *
     * 非平台租户一律强制私有 —— 不然任何一个租户都能把自己的产品塞进公共库，
     * 所有其他租户的产品列表里会突然多出别人家的东西。
     */
    private void normalizeScope(ProductSaveReqVO reqVO) {
        Long tenantId = TenantContextHolder.getTenantId();
        if (!PLATFORM_TENANT_ID.equals(tenantId)) {
            reqVO.setScope(ProductMapper.SCOPE_PRIVATE);
        } else if (reqVO.getScope() == null) {
            reqVO.setScope(ProductMapper.SCOPE_PRIVATE);
        }
    }

    /**
     * 校验这个产品当前租户能不能改
     *
     * 公开产品属于平台租户，其他租户只能读。不拦的话，
     * 租户 B 改一下价格，租户 C 的列表里同一台设备的价格也跟着变。
     */
    private void validateWritable(ProductDO product) {
        if (product == null) {
            return;
        }
        boolean isPublic = Integer.valueOf(ProductMapper.SCOPE_PUBLIC).equals(product.getScope());
        if (isPublic && !PLATFORM_TENANT_ID.equals(TenantContextHolder.getTenantId())) {
            throw exception(PRODUCT_PUBLIC_READONLY);
        }
    }

    @Resource
    private ProductMapper productMapper;
    @Resource
    private SaasBrandMapper brandMapper;
    @Resource
    private CategoryMapper categoryMapper;
    @Resource
    private ProductImageService productImageService;
    @Resource
    private PurchaseOrderItemMapper purchaseOrderItemMapper;
    @Resource
    private StockSaleOrderItemMapper stockSaleOrderItemMapper;
    @Resource
    private StockProjectOutItemMapper stockProjectOutItemMapper;
    @Resource
    private StockTakeItemMapper stockTakeItemMapper;
    @Resource
    private StockFlowMapper stockFlowMapper;
    @Resource
    private StockBatchMapper stockBatchMapper;
    @Resource
    private StockSnLogMapper stockSnLogMapper;
    @Resource
    private ProductCatalogService productCatalogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProduct(ProductSaveReqVO reqVO) {
        normalizeScope(reqVO);
        validateProductForSave(reqVO, null);
        ProductDO product = BeanUtils.toBean(reqVO, ProductDO.class);
        product.setId(null);
        if (reqVO.getBundleItems() != null && !reqVO.getBundleItems().isEmpty()) {
            product.setIsPackage(true);
        }
        applyPinyin(product);
        applyDefaults(product);
        productMapper.insert(product);
        if (reqVO.getSpecs() != null) {
            productCatalogService.replaceProductSpecs(product.getId(), reqVO.getSpecs());
        }
        if (reqVO.getBundleItems() != null) {
            productCatalogService.replaceBundleItems(product.getId(), reqVO.getBundleItems());
        }
        return product.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProduct(ProductSaveReqVO reqVO) {
        normalizeScope(reqVO);
        validateWritable(productMapper.selectById(reqVO.getId()));
        if (reqVO.getId() == null || productMapper.selectById(reqVO.getId()) == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        validateProductForSave(reqVO, reqVO.getId());
        ProductDO updateObj = BeanUtils.toBean(reqVO, ProductDO.class);
        if (reqVO.getBundleItems() != null && !reqVO.getBundleItems().isEmpty()) {
            updateObj.setIsPackage(true);
        }
        applyPinyin(updateObj);
        productMapper.updateById(updateObj);
        if (reqVO.getSpecs() != null) {
            productCatalogService.replaceProductSpecs(reqVO.getId(), reqVO.getSpecs());
        }
        if (Boolean.FALSE.equals(updateObj.getIsPackage())) {
            productCatalogService.clearBundleItems(reqVO.getId());
        } else if (reqVO.getBundleItems() != null) {
            productCatalogService.replaceBundleItems(reqVO.getId(), reqVO.getBundleItems());
        }
    }

    private void applyPinyin(ProductDO product) {
        if (product == null) {
            return;
        }
        String[] py = ProductPinyinUtils.parse(product.getName());
        product.setPinyin(py[0]);
        product.setPinyinAbbr(py[1]);
    }

    /**
     * 删除产品（软删），连同它的图片一起
     *
     * 为什么要动图片：删完产品后 prd_product_image 里还挂着图，
     * 图片分组页就会显示一堆「产品名为空」的图，客户第一反应是「删不干净 / 有 bug」。
     *
     * image_url 也一并清空：产品是软删（deleted=1），记录还在库里，
     * 将来若要恢复产品，带着一个指向已删图片的旧地址只会让人困惑。
     * 两步和删除本身在同一个事务里，不会出现「产品没了图还在」。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProduct(Long id) {
        validateWritable(productMapper.selectById(id));
        ProductDO product = id == null ? null : productMapper.selectById(id);
        if (product == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        // 单据/流水/批次引用产品时禁止删除：否则采购单明细、库存流水里的产品名变空，
        // 已审核采购单的「标记入库」也会因为产品不存在而永久卡死。
        validateNotReferenced(id, product.getName());
        productImageService.deleteByProductIds(List.of(id));
        productCatalogService.replaceProductSpecs(id, List.of());
        productCatalogService.clearBundleItems(id);
        clearImageUrl(List.of(id));
        productMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProductList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        for (Long id : ids) {
            ProductDO product = id == null ? null : productMapper.selectById(id);
            if (product != null) {
                validateNotReferenced(id, product.getName());
            }
        }
        productImageService.deleteByProductIds(ids);
        ids.forEach(productId -> {
            productCatalogService.replaceProductSpecs(productId, List.of());
            productCatalogService.clearBundleItems(productId);
        });
        clearImageUrl(ids);
        productMapper.deleteByIds(ids);
    }

    /** 删除产品前的引用检查，返回的每个计数都会写进错误信息，方便定位是哪类单据占着 */
    private void validateNotReferenced(Long productId, String productName) {
        long purchaseCount = count(purchaseOrderItemMapper.selectCount(PurchaseOrderItemDO::getProductId, productId));
        long saleCount = count(stockSaleOrderItemMapper.selectCount(StockSaleOrderItemDO::getProductId, productId));
        long projectOutCount = count(stockProjectOutItemMapper.selectCount(StockProjectOutItemDO::getProductId, productId));
        long takeCount = count(stockTakeItemMapper.selectCount(StockTakeItemDO::getProductId, productId));
        long flowCount = count(stockFlowMapper.selectCount(StockFlowDO::getProductId, productId));
        // SN 台账也算「流水」：删产品后 SN 追溯就断了，和库存流水一样不可接受
        flowCount += count(stockSnLogMapper.selectCount(StockSnLogDO::getProductId, productId));
        long batchCount = count(stockBatchMapper.selectCount(StockBatchDO::getProductId, productId));
        if (purchaseCount + saleCount + projectOutCount + takeCount + flowCount + batchCount > 0) {
            throw exception(PRODUCT_IN_USE, productName,
                    purchaseCount, saleCount, projectOutCount, takeCount, flowCount, batchCount);
        }
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    /**
     * 清空主图快捷字段
     *
     * 用 update wrapper 而不是 updateById：updateById 会忽略 null，
     * 清空 image_url 这种「把字段置空」的操作它做不到。
     */
    private void clearImageUrl(Collection<Long> ids) {
        productMapper.update(null, new LambdaUpdateWrapper<ProductDO>()
                .set(ProductDO::getImageUrl, null)
                .in(ProductDO::getId, ids));
    }

    @Override
    public ProductDO getProduct(Long id) {
        return productMapper.selectById(id);
    }

    @Override
    public PageResult<ProductDO> getProductPage(ProductPageReqVO reqVO) {
        // 关掉租户拦截器，改由 SQL 里的 (tenant_id = 当前 OR scope = 公开) 控制可见性。
        // 不关的话，公开产品（属于平台租户）会被拦截器直接过滤掉，普通租户就看不到公共库了。
        Long tenantId = TenantContextHolder.getTenantId();
        return TenantUtils.executeIgnore(() -> productMapper.selectPage(reqVO, tenantId));
    }

    @Override
    public List<ProductDO> getProductList(String keyword, int limit) {
        Long tenantId = TenantContextHolder.getTenantId();
        return TenantUtils.executeIgnore(
                () -> productMapper.selectListByStatus(0, tenantId, keyword, limit));
    }

    @Override
    public List<BrandDO> getBrandList() {
        return brandMapper.selectListOrdered();
    }

    @Override
    public List<CategoryDO> getCategoryList() {
        return categoryMapper.selectListOrdered();
    }

    // ==================== 私有方法 ====================

    /**
     * 保存前校验
     *
     * 价格三条硬规则（任何一条不满足都不允许入库）：
     *   1. 成本价 <= 市场价
     *   2. 最低零售价 >= 成本价（否则打折打下去就亏）
     *   3. 最低零售价 <= 市场价
     *
     * 规则本体在 ProductPriceValidator，批量导入用的是同一份 ——
     * 以前导入自己另写一套（其实是没写），同一份数据表单拦住、导入放行。
     */
    private void validateProductForSave(ProductSaveReqVO reqVO, Long excludeId) {
        // 条码唯一（填了才校验）
        if (reqVO.getBarcode() != null && !reqVO.getBarcode().isBlank()) {
            ProductDO exists = productMapper.selectByBarcode(reqVO.getBarcode().trim());
            if (exists != null && !exists.getId().equals(excludeId)) {
                throw exception(PRODUCT_BARCODE_DUPLICATE);
            }
        }
        ProductPriceValidator.validateOrThrow(
                reqVO.getCostPrice(), reqVO.getMarketPrice(), reqVO.getMinRetailPrice());
    }

    /** 补默认值：开关类字段为空时给合理默认值，避免前端漏传导致业务判断异常 */
    private void applyDefaults(ProductDO product) {
        if (product.getStatus() == null) {
            product.setStatus(0);
        }
        if (product.getShowOnMap() == null) {
            product.setShowOnMap(true);
        }
        if (product.getAllowDiscount() == null) {
            product.setAllowDiscount(true);
        }
        if (product.getCountSurcharge() == null) {
            product.setCountSurcharge(true);
        }
        if (product.getEnableSn() == null) {
            product.setEnableSn(false);
        }
        if (product.getEnableBatch() == null) {
            product.setEnableBatch(false);
        }
        if (product.getIsCommon() == null) {
            product.setIsCommon(false);
        }
        if (product.getIsPackage() == null) {
            product.setIsPackage(false);
        }
        if (product.getMultiAttr() == null) {
            product.setMultiAttr(false);
        }
        if (product.getUnit() == null || product.getUnit().isBlank()) {
            product.setUnit("个");
        }
    }
}
