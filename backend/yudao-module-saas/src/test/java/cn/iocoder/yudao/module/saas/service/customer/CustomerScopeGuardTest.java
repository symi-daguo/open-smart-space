/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 客户（手机号 PII）直读直写的部门归属校验回归测试。
 *
 * <p>不连库、不起 Spring：登录人挂在 10 号部门。跨门店 / 空部门客户直读必须走
 * 业务错误码 {@code 1_100_001_017}（无权操作其他门店的客户），不得裸抛 500 / 堆栈；
 * 同部门放行；批量回填按读侧范围过滤，范围外客户不出现在结果里。</p>
 */
@ExtendWith(MockitoExtension.class)
class CustomerScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;
    private static final long CUSTOMER_NO_PERMISSION = 1_100_001_017L;
    // 注：ex.getCode() 为 Long，比较时拆箱为 long，避免 assertEquals(Long, long) 重载歧义

    @Mock
    private CustomerMapper customerMapper;

    @InjectMocks
    private CustomerServiceImpl service;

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
        c.setName("客户-" + id);
        return c;
    }

    @Test
    @DisplayName("getCustomer：跨门店客户直链读取 → 抛业务错误码，不返回 PII")
    void getCustomer_crossDept_forbidden() {
        when(customerMapper.selectById(201L)).thenReturn(customer(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getCustomer(201L));
        assertEquals(CUSTOMER_NO_PERMISSION, ex.getCode().longValue());
    }

    @Test
    @DisplayName("getCustomer：空部门历史客户 → 非超管拒绝，走业务错误码")
    void getCustomer_nullDept_forbiddenForNonAdmin() {
        when(customerMapper.selectById(301L)).thenReturn(customer(301L, null));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getCustomer(301L));
        assertEquals(CUSTOMER_NO_PERMISSION, ex.getCode().longValue());
    }

    @Test
    @DisplayName("getCustomer：同部门客户正常返回，不削弱原有读取行为")
    void getCustomer_sameDept_allowed() {
        CustomerDO mine = customer(101L, OWN_DEPT);
        when(customerMapper.selectById(101L)).thenReturn(mine);

        assertEquals(mine, service.getCustomer(101L));
    }

    @Test
    @DisplayName("getCustomer：不存在返回 null，不抛错")
    void getCustomer_notExists_returnsNull() {
        when(customerMapper.selectById(404L)).thenReturn(null);
        assertNull(service.getCustomer(404L));
    }

    @Test
    @DisplayName("getCustomerList：范围外 / 空部门客户被过滤，只回填可见门店客户")
    void getCustomerList_filtersInvisible() {
        when(customerMapper.selectByIds(any())).thenReturn(List.of(
                customer(101L, OWN_DEPT),
                customer(201L, OTHER_DEPT),
                customer(301L, null)));

        List<CustomerDO> result = service.getCustomerList(List.of(101L, 201L, 301L));
        assertEquals(1, result.size());
        assertEquals(101L, result.get(0).getId());
        assertTrue(result.stream().noneMatch(c -> Long.valueOf(201L).equals(c.getId())));
    }
}
