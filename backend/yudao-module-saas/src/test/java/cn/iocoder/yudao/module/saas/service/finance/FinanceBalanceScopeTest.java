/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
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

import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.BALANCE_DEPT_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * 结存归档门店归属回归测试（v1.1.2）：非超管跨门店 / 空部门数据一律走业务错误码，
 * 不裸抛 500；超管全量口径不变。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinanceBalanceScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private FinanceBalanceMapper financeBalanceMapper;
    @Mock
    private VoucherMapper voucherMapper;
    @Mock
    private FinanceFlowMapper financeFlowMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private FinanceBalanceServiceImpl service;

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

    @Test
    @DisplayName("对账：跨门店部门 → 抛 BALANCE_DEPT_NO_PERMISSION（非 500）")
    void checkBalance_crossDept_forbidden() {
        login(OWN_DEPT);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.checkBalance(OTHER_DEPT, "2026-11"));
        assertEquals(BALANCE_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("归档：跨门店部门 → 抛 BALANCE_DEPT_NO_PERMISSION")
    void archiveBalance_crossDept_forbidden() {
        login(OWN_DEPT);
        var reqVO = new cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveReqVO();
        reqVO.setDeptId(OTHER_DEPT);
        reqVO.setPeriod("2026-11");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.archiveBalance(reqVO));
        assertEquals(BALANCE_DEPT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("对账：本部门放行，进入汇总（凭证查询被 mock 为空）")
    void checkBalance_sameDept_allowed() {
        login(OWN_DEPT);
        when(voucherMapper.selectListByPeriod(anyLong(), any(), any(), any())).thenReturn(Collections.emptyList());

        var resp = service.checkBalance(OWN_DEPT, "2026-11");
        assertEquals(OWN_DEPT, resp.getDeptId());
    }

    @Test
    @DisplayName("超管 ALL：跨门店对账放行（口径不变）")
    void checkBalance_superAdmin_crossDeptAllowed() {
        when(securityFrameworkService.hasAnyRoles("super_admin")).thenReturn(true);
        login(OWN_DEPT);
        when(voucherMapper.selectListByPeriod(anyLong(), any(), any(), any())).thenReturn(Collections.emptyList());

        var resp = service.checkBalance(OTHER_DEPT, "2026-11");
        assertEquals(OTHER_DEPT, resp.getDeptId());
    }
}
