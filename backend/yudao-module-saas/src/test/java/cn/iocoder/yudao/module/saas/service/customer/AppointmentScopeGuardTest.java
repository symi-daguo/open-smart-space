/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerAppointmentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerAppointmentMapper;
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
import java.util.Map;

import static cn.iocoder.yudao.module.saas.enums.CustomerExtraErrorCode.APPOINTMENT_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * 预约直读的部门归属校验回归测试。
 *
 * <p>不连库、不起 Spring：登录人挂 10 号部门；跨门店 / 空部门预约走业务错误码
 * {@code APPOINTMENT_NO_PERMISSION}，同部门放行，不存在返回业务异常。</p>
 */
@ExtendWith(MockitoExtension.class)
class AppointmentScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private CustomerAppointmentMapper customerAppointmentMapper;

    @InjectMocks
    private CustomerAppointmentServiceImpl service;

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

    private static CustomerAppointmentDO appointment(Long id, Long deptId) {
        CustomerAppointmentDO a = new CustomerAppointmentDO();
        a.setId(id);
        a.setDeptId(deptId);
        return a;
    }

    @Test
    @DisplayName("getAppointment：跨门店预约直读 → 抛 APPOINTMENT_NO_PERMISSION")
    void getAppointment_crossDept_forbidden() {
        when(customerAppointmentMapper.selectById(201L)).thenReturn(appointment(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getAppointment(201L));
        assertEquals(APPOINTMENT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getAppointment：空部门历史预约 → 非超管拒绝")
    void getAppointment_nullDept_forbidden() {
        when(customerAppointmentMapper.selectById(301L)).thenReturn(appointment(301L, null));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getAppointment(301L));
        assertEquals(APPOINTMENT_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getAppointment：同部门预约正常返回")
    void getAppointment_sameDept_allowed() {
        CustomerAppointmentDO mine = appointment(101L, OWN_DEPT);
        when(customerAppointmentMapper.selectById(101L)).thenReturn(mine);

        assertSame(mine, service.getAppointment(101L));
    }

    @Test
    @DisplayName("getAppointment：预约不存在 → 业务异常，不裸抛 500")
    void getAppointment_notExists_throwsBusinessError() {
        when(customerAppointmentMapper.selectById(404L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.getAppointment(404L));
    }
}
