/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.SALE_ORDER_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.SALE_ORDER_PRICE_BELOW_MIN_RETAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * 销售单价格闸门：
 * 0 元成交会真实出库（等于白送），必须在建单时拦住；赠品行是显式放行口径。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockSaleItemPriceTest {

    private static final Long PRODUCT_ID = 1001L;

    @Mock
    private ProductMapper productMapper;

    @InjectMocks
    private StockSaleServiceImpl service;

    @BeforeEach
    void setUp() {
        ProductDO product = new ProductDO();
        product.setId(PRODUCT_ID);
        product.setName("测试产品");
        product.setMinRetailPrice(new BigDecimal("100.00"));
        when(productMapper.selectVisibleByIds(anyCollection(), any())).thenReturn(List.of(product));
    }

    @Test
    @DisplayName("非赠品 0 元：拒绝建单")
    void rejectsZeroPriceForNormalLine() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> build(item("0.00", false)));
        assertEquals(SALE_ORDER_AMOUNT_INVALID.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("赠品 0 元：允许，金额与单价都记 0")
    void allowsZeroPriceForGiftLine() {
        List<StockSaleOrderItemDO> items = build(item("0.00", true));
        assertEquals(1, items.size());
        assertEquals(0, BigDecimal.ZERO.compareTo(items.get(0).getPrice()));
        assertEquals(0, BigDecimal.ZERO.compareTo(items.get(0).getAmount()));
    }

    @Test
    @DisplayName("低于最低零售价：按现有权限口径拦截")
    void rejectsPriceBelowMinRetail() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> build(item("99.00", false)));
        assertEquals(SALE_ORDER_PRICE_BELOW_MIN_RETAIL.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("正常价格：金额 = 单价 × 数量")
    void acceptsNormalPrice() {
        List<StockSaleOrderItemDO> items = build(item("120.00", false));
        assertEquals(0, new BigDecimal("240.00").compareTo(items.get(0).getAmount()));
    }

    @SuppressWarnings("unchecked")
    private List<StockSaleOrderItemDO> build(StockSaleOrderSaveReqVO.Item row) {
        StockSaleOrderSaveReqVO reqVO = new StockSaleOrderSaveReqVO();
        reqVO.setItems(List.of(row));
        return (List<StockSaleOrderItemDO>) ReflectionTestUtils.invokeMethod(service, "buildItems", reqVO);
    }

    private static StockSaleOrderSaveReqVO.Item item(String price, boolean gift) {
        StockSaleOrderSaveReqVO.Item row = new StockSaleOrderSaveReqVO.Item();
        row.setProductId(PRODUCT_ID);
        row.setQuantity(2);
        row.setPrice(new BigDecimal(price));
        row.setGift(gift);
        return row;
    }
}
