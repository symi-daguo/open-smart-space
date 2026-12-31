/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.WarehouseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static cn.iocoder.yudao.module.saas.stock.StockErrorCode.WAREHOUSE_IN_USE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 删仓库前要拦住单据/流水/批次引用，否则已审核采购单会永久卡死 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WarehouseDeleteGuardTest {

    private static final Long WAREHOUSE_ID = 10L;

    @Mock
    private WarehouseMapper warehouseMapper;
    @Mock
    private StockBalanceMapper stockBalanceMapper;
    @Mock
    private PurchaseOrderMapper purchaseOrderMapper;
    @Mock
    private StockSaleOrderMapper stockSaleOrderMapper;
    @Mock
    private StockProjectOutMapper stockProjectOutMapper;
    @Mock
    private StockTakeMapper stockTakeMapper;
    @Mock
    private StockFlowMapper stockFlowMapper;
    @Mock
    private StockBatchMapper stockBatchMapper;

    @InjectMocks
    private WarehouseServiceImpl service;

    @Test
    @DisplayName("仍有采购单引用：拒绝删除，并报出各类引用数量")
    void rejectsDeleteWhenPurchaseOrderReferencesIt() {
        WarehouseDO warehouse = new WarehouseDO();
        warehouse.setId(WAREHOUSE_ID);
        warehouse.setName("总仓");
        warehouse.setIsDefault(false);
        when(warehouseMapper.selectById(WAREHOUSE_ID)).thenReturn(warehouse);
        when(stockBalanceMapper.selectCountInStock(WAREHOUSE_ID)).thenReturn(0L);
        doReturn(1L).when(purchaseOrderMapper).selectCount(any(SFunction.class), eq(WAREHOUSE_ID));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.deleteWarehouse(WAREHOUSE_ID));

        assertEquals(WAREHOUSE_IN_USE.getCode(), ex.getCode());
        verify(warehouseMapper, never()).deleteById(WAREHOUSE_ID);
    }
}
