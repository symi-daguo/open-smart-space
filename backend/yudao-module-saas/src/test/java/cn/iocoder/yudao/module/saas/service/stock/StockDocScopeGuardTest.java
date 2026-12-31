/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.PROJECT_OUT_DEPT_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.SALE_ORDER_DEPT_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.StockTakeErrorCode.STOCK_TAKE_DEPT_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * 库存单据（销售单 / 项目出货单 / 盘点单）跨门店直读拦截回归测试。
 *
 * <p>三类单据自身无 dept_id 列，按业务锚点解析所属门店：销售单=客户→仓库；
 * 出货单=关联项目；盘点单=所属仓库。跨门店 / 空锚点一律走业务错误码，不裸抛 500。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockDocScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private StockSaleOrderMapper saleOrderMapper;
    @Mock
    private CustomerMapper customerMapper;
    @Mock
    private StockProjectOutMapper projectOutMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private StockTakeMapper takeMapper;
    @Mock
    private WarehouseService warehouseService;

    @InjectMocks
    private StockSaleServiceImpl saleService;
    @InjectMocks
    private StockProjectOutServiceImpl outService;
    @InjectMocks
    private StockTakeServiceImpl takeService;

    @BeforeEach
    void setUpSecurityContext() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    @AfterEach
    void tearDownSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static CustomerDO customer(Long id, Long deptId) {
        CustomerDO c = new CustomerDO();
        c.setId(id);
        c.setDeptId(deptId);
        return c;
    }

    private static WarehouseDO warehouse(Long id, Long deptId) {
        WarehouseDO w = new WarehouseDO();
        w.setId(id);
        w.setDeptId(deptId);
        return w;
    }

    @Test
    @DisplayName("销售单：客户锚点跨门店 → 抛 SALE_ORDER_DEPT_NO_PERMISSION")
    void saleOrder_crossDeptByCustomer_forbidden() {
        StockSaleOrderDO order = new StockSaleOrderDO();
        order.setId(1L);
        order.setCustomerId(101L);
        when(saleOrderMapper.selectById(1L)).thenReturn(order);
        when(customerMapper.selectById(101L)).thenReturn(customer(101L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> saleService.getSaleOrder(1L));
        assertEquals(SALE_ORDER_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("销售单：仓库锚点跨门店（客户为空）→ 抛 SALE_ORDER_DEPT_NO_PERMISSION")
    void saleOrder_crossDeptByWarehouse_forbidden() {
        StockSaleOrderDO order = new StockSaleOrderDO();
        order.setId(2L);
        order.setWarehouseId(7L);
        when(saleOrderMapper.selectById(2L)).thenReturn(order);
        when(customerMapper.selectById(anyLong())).thenReturn(null);
        when(warehouseService.getWarehouse(7L)).thenReturn(warehouse(7L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> saleService.getSaleOrder(2L));
        assertEquals(SALE_ORDER_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("销售单：锚点为空（无客户/无仓库）→ 非超管拒绝，走业务错误码")
    void saleOrder_nullAnchor_forbidden() {
        StockSaleOrderDO order = new StockSaleOrderDO();
        order.setId(3L);
        when(saleOrderMapper.selectById(3L)).thenReturn(order);
        when(customerMapper.selectById(anyLong())).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> saleService.getSaleOrder(3L));
        assertEquals(SALE_ORDER_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("项目出货单：项目锚点跨门店 → 抛 PROJECT_OUT_DEPT_NO_PERMISSION")
    void projectOut_crossDept_forbidden() {
        StockProjectOutDO out = new StockProjectOutDO();
        out.setId(1L);
        out.setProjectId(201L);
        when(projectOutMapper.selectById(1L)).thenReturn(out);
        ProjectDO project = new ProjectDO();
        project.setId(201L);
        project.setDeptId(OTHER_DEPT);
        when(projectMapper.selectById(201L)).thenReturn(project);

        ServiceException ex = assertThrows(ServiceException.class, () -> outService.getProjectOut(1L));
        assertEquals(PROJECT_OUT_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("盘点单：仓库锚点跨门店 → 抛 STOCK_TAKE_DEPT_NO_PERMISSION")
    void take_crossDept_forbidden() {
        StockTakeDO take = new StockTakeDO();
        take.setId(1L);
        take.setWarehouseId(7L);
        when(takeMapper.selectById(1L)).thenReturn(take);
        when(warehouseService.getWarehouse(7L)).thenReturn(warehouse(7L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> takeService.getTake(1L));
        assertEquals(STOCK_TAKE_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }
}
