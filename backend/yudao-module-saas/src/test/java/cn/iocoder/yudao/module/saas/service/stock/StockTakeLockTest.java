/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeQtySaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 盘点录入与审核并发：两侧都走 selectByIdForUpdate（SELECT ... FOR UPDATE），
 * 后到方必须等先到方提交，审核读到的才是最终明细。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockTakeLockTest {

    private static final Long TAKE_ID = 200L;

    @Mock
    private StockTakeMapper takeMapper;
    @Mock
    private StockTakeItemMapper itemMapper;
    @Mock
    private WarehouseService warehouseService;

    @InjectMocks
    private StockTakeServiceImpl service;

    @BeforeEach
    void setUpScope() throws Exception {
        // 本用例验证行锁，不验证部门归属：按超管上下文放行，避免夹具缺登录上下文被守卫拦截
        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        when(security.hasAnyRoles("super_admin")).thenReturn(true);
        Field field = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        field.setAccessible(true);
        field.set(null, security);
        WarehouseDO warehouse = new WarehouseDO();
        warehouse.setId(1L);
        warehouse.setDeptId(0L);
        when(warehouseService.getWarehouse(anyLong())).thenReturn(warehouse);
    }

    @AfterEach
    void tearDownScope() throws Exception {
        Field field = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        field.setAccessible(true);
        field.set(null, null);
    }

    @Test
    @DisplayName("录入实盘：必须先用行锁读取盘点单")
    void saveActualQtyUsesRowLock() {
        StockTakeDO take = new StockTakeDO();
        take.setId(TAKE_ID);
        take.setWarehouseId(1L);
        take.setStatus(StockTakeServiceImpl.STATUS_COUNTING);
        when(takeMapper.selectByIdForUpdate(TAKE_ID)).thenReturn(take);
        when(itemMapper.selectListByTakeId(TAKE_ID)).thenReturn(Collections.emptyList());

        StockTakeQtySaveReqVO reqVO = new StockTakeQtySaveReqVO();
        reqVO.setTakeId(TAKE_ID);
        reqVO.setItems(List.of());
        service.saveActualQty(reqVO);

        verify(takeMapper).selectByIdForUpdate(TAKE_ID);
        verify(takeMapper, never()).selectById(anyLong());
    }
}
