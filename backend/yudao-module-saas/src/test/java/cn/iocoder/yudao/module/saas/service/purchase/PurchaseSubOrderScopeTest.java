/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseStockPrepMapper;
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
import java.util.Map;

import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.CONTRACT_DEPT_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.REQUISITION_DEPT_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.STOCK_PREP_DEPT_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 采购子单（合同 / 要货单 / 备货单）直读门店归属回归测试（v1.1.2）：
 * 跨门店按 id 直读一律走业务错误码，不裸抛 500；空部门数据同口径拒绝。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PurchaseSubOrderScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private PurchaseContractMapper contractMapper;
    @Mock
    private PurchaseRequisitionMapper reqMapper;
    @Mock
    private PurchaseStockPrepMapper prepMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private PurchaseContractServiceImpl contractService;
    @InjectMocks
    private PurchaseRequisitionServiceImpl requisitionService;
    @InjectMocks
    private PurchaseStockPrepServiceImpl prepService;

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

    private void login() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    @Test
    @DisplayName("采购合同：跨门店直读 → CONTRACT_DEPT_NO_PERMISSION")
    void contract_crossDept_forbidden() {
        login();
        PurchaseContractDO c = new PurchaseContractDO();
        c.setId(1L);
        c.setDeptId(OTHER_DEPT);
        when(contractMapper.selectById(1L)).thenReturn(c);

        ServiceException ex = assertThrows(ServiceException.class, () -> contractService.getContract(1L));
        assertEquals(CONTRACT_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("要货单：跨门店直读 → REQUISITION_DEPT_NO_PERMISSION")
    void requisition_crossDept_forbidden() {
        login();
        PurchaseRequisitionDO r = new PurchaseRequisitionDO();
        r.setId(1L);
        r.setDeptId(OTHER_DEPT);
        when(reqMapper.selectById(1L)).thenReturn(r);

        ServiceException ex = assertThrows(ServiceException.class, () -> requisitionService.getRequisition(1L));
        assertEquals(REQUISITION_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("备货单：跨门店直读 → STOCK_PREP_DEPT_NO_PERMISSION")
    void prep_crossDept_forbidden() {
        login();
        PurchaseStockPrepDO p = new PurchaseStockPrepDO();
        p.setId(1L);
        p.setDeptId(OTHER_DEPT);
        when(prepMapper.selectById(1L)).thenReturn(p);

        ServiceException ex = assertThrows(ServiceException.class, () -> prepService.getPrep(1L));
        assertEquals(STOCK_PREP_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }
}
