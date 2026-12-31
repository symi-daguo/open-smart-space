/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSnLogDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSnLogMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.SN_WAREHOUSE_MISMATCH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SN 出库必须校验「码所属仓库 = 出库仓库」，否则账实立刻错位 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockSnWarehouseTest {

    @Mock
    private StockSnLogMapper stockSnLogMapper;
    @Mock
    private ProductMapper productMapper;

    @InjectMocks
    private StockSnServiceImpl service;

    @Test
    @DisplayName("SN 属于其它仓库：报业务错误，不改任何码状态")
    void rejectsSnFromAnotherWarehouse() {
        mockSnProduct();
        StockSnLogDO sn = sn(1L, "SN001", 20L);
        when(stockSnLogMapper.selectListByProductAndCodes(anyLong(), any())).thenReturn(List.of(sn));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.outbound(10L, 1001L, 1, List.of("SN001"),
                        "XS001", 1, null, null, "第 1 行"));

        assertEquals(SN_WAREHOUSE_MISMATCH.getCode(), ex.getCode());
        verify(stockSnLogMapper, never()).updateById(any(StockSnLogDO.class));
    }

    private void mockSnProduct() {
        ProductDO product = new ProductDO();
        product.setId(1001L);
        product.setEnableSn(true);
        when(productMapper.selectById(1001L)).thenReturn(product);
    }

    private static StockSnLogDO sn(Long id, String code, Long warehouseId) {
        StockSnLogDO sn = new StockSnLogDO();
        sn.setId(id);
        sn.setSnCode(code);
        sn.setWarehouseId(warehouseId);
        sn.setStatus(1);
        return sn;
    }
}
