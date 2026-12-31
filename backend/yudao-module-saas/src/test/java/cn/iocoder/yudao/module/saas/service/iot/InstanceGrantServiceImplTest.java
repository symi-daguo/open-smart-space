/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.dal.dataobject.iot.InstanceGrantDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.HaInstanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.InstanceGrantMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 实例授权判定单测：锁死 canManage 只在「管理级」放行。
 *
 * <p>为什么必须有：修复前 canManage 从未被调用，只读账号也能改实例、拿 frp 明文配置。
 * 这里不连库、不起 Spring，只验证「查看 / 控制 / 管理」三档的边界。
 */
@ExtendWith(MockitoExtension.class)
class InstanceGrantServiceImplTest {

    private static final Long USER_ID = 99L;
    private static final Long INSTANCE_ID = 10L;

    @Mock
    private InstanceGrantMapper grantMapper;
    @Mock
    private HaInstanceMapper haInstanceMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private PermissionApi permissionApi;

    @InjectMocks
    private InstanceGrantServiceImpl service;

    private void mockRestrictedTenant(int level) {
        // 租户配过授权 → 进入受限模式
        when(grantMapper.selectCountAll()).thenReturn(1L);
        InstanceGrantDO grant = new InstanceGrantDO();
        grant.setInstanceId(INSTANCE_ID);
        grant.setUserId(USER_ID);
        grant.setGrantLevel(level);
        when(grantMapper.selectValidListByUserId(USER_ID)).thenReturn(List.of(grant));
        when(grantMapper.selectValidByInstanceIdAndUserId(INSTANCE_ID, USER_ID)).thenReturn(grant);
    }

    private void mockNotAdmin() {
        lenient().when(permissionApi.hasAnyRoles(eq(USER_ID), any(String[].class))).thenReturn(false);
        lenient().when(permissionApi.hasAnyPermissions(eq(USER_ID), any(String[].class))).thenReturn(false);
    }

    @Test
    void viewLevelCannotControlOrManage() {
        mockNotAdmin();
        mockRestrictedTenant(InstanceGrantService.LEVEL_VIEW);

        assertTrue(service.canAccess(USER_ID, INSTANCE_ID));
        assertFalse(service.canControl(USER_ID, INSTANCE_ID));
        assertFalse(service.canManage(USER_ID, INSTANCE_ID));
    }

    @Test
    void controlLevelCannotManage() {
        mockNotAdmin();
        mockRestrictedTenant(InstanceGrantService.LEVEL_CONTROL);

        assertTrue(service.canControl(USER_ID, INSTANCE_ID));
        assertFalse(service.canManage(USER_ID, INSTANCE_ID));
    }

    @Test
    void manageLevelCanManage() {
        mockNotAdmin();
        mockRestrictedTenant(InstanceGrantService.LEVEL_MANAGE);

        assertTrue(service.canManage(USER_ID, INSTANCE_ID));
    }

    @Test
    void unconfiguredTenantKeepsUnrestricted() {
        mockNotAdmin();
        when(grantMapper.selectCountAll()).thenReturn(0L);

        assertTrue(service.canManage(USER_ID, INSTANCE_ID));
    }

}
