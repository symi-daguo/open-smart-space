/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.WarehouseMapper;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.saas.purchase.PurchaseErrorCode.ORDER_BATCH_REQUIRED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 启用批次的产品入库必须写批次台账；没写就拒绝入库 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PurchaseOrderBatchInboundTest {

    private static final Long ORDER_ID = 100L;
    private static final Long WAREHOUSE_ID = 10L;
    private static final Long PRODUCT_ID = 1001L;
    private static final String ORDER_NO = "CG202612020001";

    @Mock
    private PurchaseOrderMapper orderMapper;
    @Mock
    private PurchaseOrderItemMapper itemMapper;
    @Mock
    private WarehouseMapper warehouseMapper;
    @Mock
    private ProductMapper productMapper;
    @Mock
    private StockService stockService;
    @Mock
    private StockBatchService stockBatchService;

    @InjectMocks
    private PurchaseOrderServiceImpl service;

    @Test
    @DisplayName("启用批次但未填批次号：拒绝入库，不写库存")
    void rejectsBatchProductWithoutBatchNo() {
        mockOrder();
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item(null)));
        when(productMapper.selectByIds(anyCollection())).thenReturn(List.of(batchProduct()));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK));

        assertEquals(ORDER_BATCH_REQUIRED.getCode(), ex.getCode());
        verify(stockService, never()).stockIn(any());
    }

    @Test
    @DisplayName("启用批次且填了批次号：入库同时写批次台账")
    void writesBatchLedgerOnInbound() {
        mockOrder();
        when(itemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item("B20261202")));
        when(productMapper.selectByIds(anyCollection())).thenReturn(List.of(batchProduct()));

        service.updateOrderStatus(ORDER_ID, PurchaseOrderServiceImpl.STATUS_INSTOCK);

        verify(stockService).stockIn(any());
        verify(stockBatchService).recordInbound(eq(WAREHOUSE_ID), eq(PRODUCT_ID), eq("B20261202"),
                eq(10), any(BigDecimal.class), any(), eq(ORDER_NO));
    }

    private void mockOrder() {
        PurchaseOrderDO order = new PurchaseOrderDO();
        order.setId(ORDER_ID);
        order.setOrderNo(ORDER_NO);
        order.setStatus(PurchaseOrderServiceImpl.STATUS_APPROVED);
        order.setWarehouseId(WAREHOUSE_ID);
        when(orderMapper.selectById(ORDER_ID)).thenReturn(order);
        when(orderMapper.updateStatusIfMatch(anyLong(), anyInt(), anyInt())).thenReturn(1);
    }

    private static ProductDO batchProduct() {
        ProductDO product = new ProductDO();
        product.setId(PRODUCT_ID);
        product.setName("批次产品");
        product.setEnableBatch(true);
        return product;
    }

    private static PurchaseOrderItemDO item(String batchNo) {
        PurchaseOrderItemDO item = new PurchaseOrderItemDO();
        item.setId(1L);
        item.setOrderId(ORDER_ID);
        item.setProductId(PRODUCT_ID);
        item.setQuantity(10);
        item.setReceivedQty(0);
        item.setBatchNo(batchNo);
        item.setPrice(new BigDecimal("20.00"));
        return item;
    }
}
