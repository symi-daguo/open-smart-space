/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductLevelPriceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductLevelPriceSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelPriceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.PriceLevelMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.PriceLevelPriceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PRODUCT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ProductPriceErrorCode.*;

/**
 * 价格等级 Service 实现
 *
 * 【为什么不缓存「等级价」】
 * 等级价 = 折扣率 × 最低零售价，只在读取时现算。落库的话，折扣率一改
 * （八折 → 七五折）就得批量刷一遍所有产品，漏刷一个就是一笔错报价。
 * 现在只有「人手动覆盖过」的那部分落 prd_price_level_price，其余随时跟着折扣走。
 */
@Service
@Validated
@Slf4j
public class PriceLevelServiceImpl implements PriceLevelService {

    private static final BigDecimal MIN_DISCOUNT = new BigDecimal("0.01");
    private static final BigDecimal MAX_DISCOUNT = new BigDecimal("1.00");
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999.99");
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{2,32}$");

    @Resource
    private PriceLevelMapper priceLevelMapper;
    @Resource
    private PriceLevelPriceMapper priceLevelPriceMapper;
    @Resource
    private ProductMapper priceProductMapper;
    @Resource
    private CustomerMapper priceCustomerMapper;

    // ==================== 等级 CRUD ====================

    @Override
    public PageResult<PriceLevelDO> getPriceLevelPage(PriceLevelPageReqVO reqVO) {
        return priceLevelMapper.selectPage(reqVO);
    }

    @Override
    public List<PriceLevelDO> getEnabledPriceLevelList() {
        return priceLevelMapper.selectListEnabled();
    }

    @Override
    public PriceLevelDO getPriceLevel(Long id) {
        return id == null ? null : priceLevelMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPriceLevel(PriceLevelSaveReqVO reqVO) {
        PriceLevelDO level = buildLevel(reqVO, null);
        // 先建的非默认等级不用动别人；只有「设为默认」要抢占唯一的默认位
        if (Boolean.TRUE.equals(level.getIsDefault())) {
            clearOtherDefaults(null);
        }
        priceLevelMapper.insert(level);
        return level.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePriceLevel(PriceLevelSaveReqVO reqVO) {
        PriceLevelDO existing = validateLevelExists(reqVO.getId());
        PriceLevelDO level = buildLevel(reqVO, existing);
        if (Boolean.TRUE.equals(level.getIsDefault())) {
            clearOtherDefaults(level.getId());
        }
        priceLevelMapper.updateById(level);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePriceLevel(Long id) {
        PriceLevelDO level = validateLevelExists(id);
        // 被客户挂着的等级不能删：删了这些客户就变成「等级不存在」，取价直接掉到最低零售价
        Long customerCount = priceCustomerMapper.selectCount(new LambdaQueryWrapperX<CustomerDO>()
                .eq(CustomerDO::getPriceLevelId, id));
        Long priceCount = priceLevelPriceMapper.selectCountByLevelId(id);
        long used = (customerCount == null ? 0 : customerCount) + (priceCount == null ? 0 : priceCount);
        if (used > 0) {
            throw exception(PRICE_LEVEL_IN_USE, level.getName(), used);
        }
        priceLevelMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePriceLevelStatus(Long id, Integer status) {
        PriceLevelDO level = validateLevelExists(id);
        if (status == null || (status != PriceLevelDO.STATUS_ENABLED && status != PriceLevelDO.STATUS_DISABLED)) {
            throw exception(PRICE_LEVEL_STATUS_INVALID);
        }
        PriceLevelDO updateObj = new PriceLevelDO();
        updateObj.setId(level.getId());
        updateObj.setStatus(status);
        // 停用默认等级时顺带摘掉默认标记：留着一个「已停用的默认等级」，
        // 下次谁想设默认会撞唯一索引，报错信息还看不出是这个原因
        if (status == PriceLevelDO.STATUS_DISABLED && Boolean.TRUE.equals(level.getIsDefault())) {
            updateObj.setIsDefault(Boolean.FALSE);
        }
        priceLevelMapper.updateById(updateObj);
    }

    // ==================== 覆盖价 ====================

    @Override
    public List<ProductLevelPriceRespVO> getProductLevelPrices(Long productId) {
        ProductDO product = validateProductVisible(productId);
        Map<Long, PriceLevelPriceDO> overrides = priceLevelPriceMapper.selectListByProductId(productId)
                .stream()
                .collect(Collectors.toMap(PriceLevelPriceDO::getPriceLevelId, Function.identity(), (a, b) -> a));

        List<PriceLevelDO> levels = priceLevelMapper.selectListAll();
        List<ProductLevelPriceRespVO> result = new ArrayList<>(levels.size());
        for (PriceLevelDO level : levels) {
            PriceLevelPriceDO override = overrides.get(level.getId());
            BigDecimal autoPrice = autoPriceOf(product.getMinRetailPrice(), level.getDiscountRate());
            BigDecimal overridePrice = override == null ? null : override.getPrice();
            ProductLevelPriceRespVO vo = new ProductLevelPriceRespVO();
            vo.setPriceLevelId(level.getId());
            vo.setLevelName(level.getName());
            vo.setLevelCode(level.getCode());
            vo.setDiscountRate(level.getDiscountRate());
            vo.setIsDefault(level.getIsDefault());
            vo.setLevelStatus(level.getStatus());
            vo.setAutoPrice(autoPrice);
            vo.setOverridePrice(overridePrice);
            vo.setOverridden(overridePrice != null);
            vo.setFinalPrice(overridePrice != null ? overridePrice : autoPrice);
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveProductLevelPrices(ProductLevelPriceSaveReqVO reqVO) {
        validateProductVisible(reqVO.getProductId());
        if (reqVO.getItems() == null || reqVO.getItems().isEmpty()) {
            return;
        }
        for (ProductLevelPriceSaveReqVO.Item item : reqVO.getItems()) {
            if (item == null || item.getPriceLevelId() == null) {
                continue;
            }
            // 逐条校验等级归属：传一个别的租户的等级 id 过来，不能让它在本租户下建出覆盖价
            PriceLevelDO level = priceLevelMapper.selectById(item.getPriceLevelId());
            if (level == null) {
                throw exception(LEVEL_PRICE_LEVEL_NOT_IN_TENANT, String.valueOf(item.getPriceLevelId()));
            }
            PriceLevelPriceDO existing = priceLevelPriceMapper.selectByProductAndLevel(
                    reqVO.getProductId(), item.getPriceLevelId());
            // 空 = 清除覆盖，回到「折扣率自动算」。用软删，保留「谁曾经覆盖过」的痕迹
            if (item.getPrice() == null) {
                if (existing != null) {
                    priceLevelPriceMapper.deleteById(existing.getId());
                }
                continue;
            }
            validatePrice(item.getPrice());
            if (existing != null) {
                PriceLevelPriceDO updateObj = new PriceLevelPriceDO();
                updateObj.setId(existing.getId());
                updateObj.setPrice(item.getPrice());
                priceLevelPriceMapper.updateById(updateObj);
            } else {
                PriceLevelPriceDO insertObj = new PriceLevelPriceDO();
                insertObj.setPriceLevelId(item.getPriceLevelId());
                insertObj.setProductId(reqVO.getProductId());
                insertObj.setPrice(item.getPrice());
                priceLevelPriceMapper.insert(insertObj);
            }
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 组装并校验等级实体
     *
     * 编码统一「去空格 + 大写」：允许大小写混写的话，gold 和 GOLD 会变成两个等级，
     * 客户挂的是哪个、报价按哪个算，事后谁也说不清。
     */
    private PriceLevelDO buildLevel(PriceLevelSaveReqVO reqVO, PriceLevelDO existing) {
        String code = reqVO.getCode() == null ? null : reqVO.getCode().trim().toUpperCase(Locale.ROOT);
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            throw exception(PRICE_LEVEL_CODE_INVALID);
        }
        String name = reqVO.getName() == null ? "" : reqVO.getName().trim();
        validateDiscount(reqVO.getDiscountRate());

        Long excludeId = existing == null ? null : existing.getId();
        PriceLevelDO sameCode = priceLevelMapper.selectByCode(code);
        if (sameCode != null && !Objects.equals(sameCode.getId(), excludeId)) {
            throw exception(PRICE_LEVEL_CODE_DUPLICATE, code);
        }
        PriceLevelDO sameName = priceLevelMapper.selectByName(name);
        if (sameName != null && !Objects.equals(sameName.getId(), excludeId)) {
            throw exception(PRICE_LEVEL_NAME_DUPLICATE, name);
        }

        PriceLevelDO level = new PriceLevelDO();
        level.setId(excludeId);
        level.setName(name);
        level.setCode(code);
        level.setDiscountRate(reqVO.getDiscountRate());
        level.setIsDefault(Boolean.TRUE.equals(reqVO.getIsDefault()));
        level.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        level.setStatus(reqVO.getStatus() == null ? PriceLevelDO.STATUS_ENABLED : reqVO.getStatus());
        level.setRemark(reqVO.getRemark());
        // 停用的等级不能当默认等级：默认等级是「客户没挂等级时算价的那一档」，
        // 挂着停用状态会出现「有默认等级、但取价时被跳过」的隐形空档
        if (Boolean.TRUE.equals(level.getIsDefault()) && level.getStatus() == PriceLevelDO.STATUS_DISABLED) {
            throw exception(PRICE_LEVEL_DISABLED, name);
        }
        return level;
    }

    private void validateDiscount(BigDecimal discountRate) {
        if (discountRate == null
                || discountRate.compareTo(MIN_DISCOUNT) < 0
                || discountRate.compareTo(MAX_DISCOUNT) > 0) {
            throw exception(PRICE_LEVEL_DISCOUNT_INVALID);
        }
    }

    private void validatePrice(BigDecimal price) {
        if (price == null || price.signum() <= 0 || price.compareTo(MAX_PRICE) > 0) {
            throw exception(LEVEL_PRICE_INVALID);
        }
    }

    private PriceLevelDO validateLevelExists(Long id) {
        PriceLevelDO level = id == null ? null : priceLevelMapper.selectById(id);
        if (level == null) {
            throw exception(PRICE_LEVEL_NOT_EXISTS);
        }
        return level;
    }

    /**
     * 摘掉其他等级的默认标记
     *
     * 保留 keepId 那一条，其余全部置 false。库里还有部分唯一索引
     * uk_prd_price_level_default 兜底（两个管理员同时点「设为默认」时才用得上）。
     */
    private void clearOtherDefaults(Long keepId) {
        LambdaUpdateWrapper<PriceLevelDO> wrapper = new LambdaUpdateWrapper<PriceLevelDO>()
                .set(PriceLevelDO::getIsDefault, Boolean.FALSE)
                .eq(PriceLevelDO::getIsDefault, Boolean.TRUE);
        if (keepId != null) {
            wrapper.ne(PriceLevelDO::getId, keepId);
        }
        priceLevelMapper.update(null, wrapper);
    }

    /**
     * 取「当前租户可见」的产品
     *
     * 不能用 selectById：公开产品属于平台租户，普通租户直接 selectById 查不到，
     * 会被误判成「产品不存在」。
     */
    private ProductDO validateProductVisible(Long productId) {
        if (productId == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> list = TenantUtils.executeIgnore(
                () -> priceProductMapper.selectVisibleByIds(List.of(productId), tenantId));
        if (list.isEmpty()) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        return list.get(0);
    }

    /** 等级自动价 = 折扣率 × 最低零售价，保留 2 位（列是 NUMERIC(12,2)） */
    private static BigDecimal autoPriceOf(BigDecimal minRetailPrice, BigDecimal discountRate) {
        if (minRetailPrice == null || discountRate == null) {
            return null;
        }
        return minRetailPrice.multiply(discountRate).setScale(2, RoundingMode.HALF_UP);
    }

}
