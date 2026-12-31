/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.reception;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionMapper;
import cn.iocoder.yudao.module.saas.service.customer.CustomerOverviewService;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 接待衍生读取（需求 / 话术 / 客户旅程）门店守卫回归测试（v1.1.2）：
 * 需求、话术先经 getReception 守卫；客户旅程经客户全景守卫，跨门店均按业务异常拒绝。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReceptionScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private ReceptionMapper receptionMapper;
    @Mock
    private CustomerOverviewService customerOverviewService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private ReceptionServiceImpl service;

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

    private ReceptionDO reception(Long id, Long deptId) {
        ReceptionDO r = new ReceptionDO();
        r.setId(id);
        r.setDeptId(deptId);
        return r;
    }

    @Test
    @DisplayName("需求：跨门店接待 → 经 getReception 守卫抛业务异常（非 500）")
    void getRequirement_crossDept_forbidden() {
        login();
        when(receptionMapper.selectById(1L)).thenReturn(reception(1L, OTHER_DEPT));

        assertThrows(ServiceException.class, () -> service.getRequirement(1L));
    }

    @Test
    @DisplayName("话术：跨门店接待 → 经 getReception 守卫抛业务异常（非 500）")
    void getTranscripts_crossDept_forbidden() {
        login();
        when(receptionMapper.selectById(1L)).thenReturn(reception(1L, OTHER_DEPT));

        assertThrows(ServiceException.class, () -> service.getTranscripts(1L));
    }

    @Test
    @DisplayName("客户旅程：跨部门客户 → 客户全景守卫抛业务异常并向上传播")
    void getCustomerJourney_crossDept_forbidden() {
        login();
        when(customerOverviewService.getCustomerOverview(5L))
                .thenThrow(new ServiceException(404, "客户不存在"));

        assertThrows(ServiceException.class, () -> service.getCustomerJourney(5L));
    }
}
