/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static cn.iocoder.yudao.module.saas.stock.StockErrorCode.STOCK_NOT_ENOUGH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** locked_qty 预占：可用量 = quantity - locked_qty，判断与写入必须原子 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockLockTest {

    private static final Long WAREHOUSE_ID = 10L;
    private static final Long PRODUCT_ID = 1001L;

    @Mock
    private StockBalanceMapper stockBalanceMapper;
    @Mock
    private WarehouseService warehouseService;

    @InjectMocks
    private StockServiceImpl service;

    @Test
    @DisplayName("可用量不足：报库存不足，不写入 locked_qty")
    void rejectsWhenAvailableNotEnough() {
        when(stockBalanceMapper.lockQuantityAtomic(WAREHOUSE_ID, PRODUCT_ID, null, 3)).thenReturn(0);
        StockBalanceDO balance = new StockBalanceDO();
        balance.setQuantity(5);
        balance.setLockedQty(3);
        when(stockBalanceMapper.selectByUnique(WAREHOUSE_ID, PRODUCT_ID, null)).thenReturn(balance);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.lockStock(WAREHOUSE_ID, PRODUCT_ID, null, 3));

        assertEquals(STOCK_NOT_ENOUGH.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("可用量足够：原子 UPDATE 成功即完成预占")
    void locksWhenEnough() {
        when(stockBalanceMapper.lockQuantityAtomic(WAREHOUSE_ID, PRODUCT_ID, "B1", 2)).thenReturn(1);

        service.lockStock(WAREHOUSE_ID, PRODUCT_ID, "B1", 2);

        verify(stockBalanceMapper).lockQuantityAtomic(WAREHOUSE_ID, PRODUCT_ID, "B1", 2);
    }

    @Test
    @DisplayName("释放预占：走 GREATEST 兜底，历史未预占也不会减成负数")
    void unlocks() {
        service.unlockStock(WAREHOUSE_ID, PRODUCT_ID, "B1", 2);

        verify(stockBalanceMapper).unlockQuantityAtomic(WAREHOUSE_ID, PRODUCT_ID, "B1", 2);
    }
}
