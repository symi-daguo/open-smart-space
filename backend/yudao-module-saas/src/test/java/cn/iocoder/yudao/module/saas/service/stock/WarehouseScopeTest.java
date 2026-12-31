/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehousePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.WarehouseMapper;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.saas.stock.StockErrorCode.WAREHOUSE_DEPT_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 仓库门店归属回归测试（v1.1.2）：仓库表带 dept_id，直读跨门店拒绝；
 * 分页 / 下拉列表按当前用户部门子树收束。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WarehouseScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private WarehouseMapper warehouseMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private WarehouseServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        when(securityFrameworkService.hasAnyRoles(any())).thenReturn(false);
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, securityFrameworkService);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, null);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
    }

    private void login(Long deptId) {
        LoginUser user = new LoginUser();
        user.setId(99L);
        if (deptId != null) {
            Map<String, String> info = new HashMap<>();
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(deptId));
            user.setInfo(info);
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    private static WarehouseDO warehouse(Long id, Long deptId) {
        WarehouseDO w = new WarehouseDO();
        w.setId(id);
        w.setDeptId(deptId);
        return w;
    }

    @Test
    @DisplayName("直读：跨门店仓库 → 抛 WAREHOUSE_DEPT_NO_PERMISSION")
    void getWarehouse_crossDept_forbidden() {
        login(OWN_DEPT);
        when(warehouseMapper.selectById(7L)).thenReturn(warehouse(7L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getWarehouse(7L));
        assertEquals(WAREHOUSE_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("直读：本部门仓库放行")
    void getWarehouse_sameDept_allowed() {
        login(OWN_DEPT);
        when(warehouseMapper.selectById(7L)).thenReturn(warehouse(7L, OWN_DEPT));

        WarehouseDO w = service.getWarehouse(7L);
        assertNotNull(w);
        assertEquals(7L, w.getId());
    }

    @Test
    @DisplayName("分页：按本部门子树收束（deptIds 非空，非 SELF）")
    void getWarehousePage_scopedToOwnSubtree() {
        login(OWN_DEPT);

        service.getWarehousePage(new WarehousePageReqVO());
        verify(warehouseMapper).selectPage(any(), eq(List.of(OWN_DEPT)), eq(false));
    }

    @Test
    @DisplayName("下拉列表：按本部门子树收束")
    void getWarehouseList_scopedToOwnSubtree() {
        login(OWN_DEPT);

        service.getWarehouseList();
        verify(warehouseMapper).selectListOrdered(eq(List.of(OWN_DEPT)), eq(false));
    }
}
