/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AgentChat 归档门店归属（resolveDeptId）数据范围回归测试。
 *
 * <p>跨部门客户 / 项目不得作为模型上下文与归档归属；越权或空部门按异常分支
 * 回退登录人部门，不把跨门店客户、项目信息注入上下文。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AgentChatScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private CustomerMapper customerMapper;
    @Mock
    private ProjectService projectService;

    @InjectMocks
    private AgentChatServiceImpl service;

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

    private Long resolve(Long customerId, Long projectId) {
        return ReflectionTestUtils.invokeMethod(service, "resolveDeptId", customerId, projectId);
    }

    @Test
    @DisplayName("跨部门客户：不作为归档归属，回退登录人部门，不再下探项目")
    void crossDeptCustomer_fallsBackToOwnDept() {
        CustomerDO c = new CustomerDO();
        c.setId(101L);
        c.setDeptId(OTHER_DEPT);
        when(customerMapper.selectById(101L)).thenReturn(c);

        assertEquals(OWN_DEPT, resolve(101L, null));
        verify(projectService, never()).getProject(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("同部门客户：归档归属取客户所属门店")
    void sameDeptCustomer_keepsCustomerDept() {
        CustomerDO c = new CustomerDO();
        c.setId(102L);
        c.setDeptId(OWN_DEPT);
        when(customerMapper.selectById(102L)).thenReturn(c);

        assertEquals(OWN_DEPT, resolve(102L, null));
    }

    @Test
    @DisplayName("跨部门项目：projectService 守卫抛异常 → 回退登录人部门，不泄露项目")
    void crossDeptProject_fallsBackToOwnDept() {
        when(customerMapper.selectById(org.mockito.ArgumentMatchers.anyLong())).thenReturn(null);
        when(projectService.getProject(201L)).thenThrow(
                new ServiceException(1_100_005_001, "无权操作其他门店的项目"));

        assertEquals(OWN_DEPT, resolve(null, 201L));
    }

    @Test
    @DisplayName("无客户 / 无项目：回退登录人部门，不抛 500")
    void noData_fallsBackToOwnDept() {
        assertEquals(OWN_DEPT, resolve(null, null));
    }

    @Test
    @DisplayName("项目锚点同部门：归档归属取项目所属门店")
    void sameDeptProject_keepsProjectDept() {
        when(customerMapper.selectById(org.mockito.ArgumentMatchers.anyLong())).thenReturn(null);
        ProjectDO p = new ProjectDO();
        p.setId(202L);
        p.setDeptId(OWN_DEPT);
        when(projectService.getProject(202L)).thenReturn(p);

        assertEquals(OWN_DEPT, resolve(null, 202L));
    }
}
