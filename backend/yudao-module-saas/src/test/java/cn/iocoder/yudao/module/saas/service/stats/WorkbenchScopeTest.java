/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberTaskRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchCalendarMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchMapper;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 工作台数据范围回归测试：未挂部门账号安全降级（warning 提示、不报 500）；
 * SELF 范围按归属人收窄、成员负荷不泄露他人、聚合 SQL 透传 ownerId/selfOnly。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkbenchScopeTest {

    private static final Long SELF_USER = 99L;

    @Mock
    private WorkbenchMapper workbenchMapper;
    @Mock
    private WorkbenchCalendarMapper workbenchCalendarMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private WorkbenchServiceImpl service;

    @BeforeEach
    void setUp() {
        when(securityFrameworkService.hasAnyRoles("super_admin")).thenReturn(false);
        when(securityFrameworkService.hasAnyRoles(any())).thenReturn(false);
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

    private void login(Long userId, Long deptId) {
        LoginUser user = new LoginUser();
        user.setId(userId);
        if (deptId != null) {
            Map<String, String> info = new HashMap<>();
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(deptId));
            user.setInfo(info);
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    private void enableSelfScope() throws Exception {
        when(securityFrameworkService.hasAnyRoles("sales")).thenReturn(true);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Set.of("sales"));
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, securityFrameworkService);
    }

    @Test
    @DisplayName("未挂部门账号：工作台不报 500，返回可读的账号配置 warning")
    void noDeptAccount_workbenchSafeWithWarning() {
        login(SELF_USER, null);

        StatsWorkbenchRespVO resp = service.getWorkbench();

        assertNotNull(resp);
        assertNotNull(resp.getToday(), "今日指标不应为 null");
        assertNotNull(resp.getWarning(), "未挂部门必须给出配置提示");
        assertTrue(resp.getWarning().contains("部门"), "提示须指向所属部门配置");
    }

    @Test
    @DisplayName("SELF：成员负荷请求他人 id → 安全返回空，不查他人任务")
    void self_memberTasksOtherUser_emptyWithoutQuery() {
        try {
            enableSelfScope();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        login(SELF_USER, 10L);

        List<MemberTaskRespVO> others = service.getMemberTasks(100L);
        assertTrue(others.isEmpty());
        verify(workbenchMapper, never()).selectMemberTasks(anyLong(), any());
    }

    @Test
    @DisplayName("SELF：成员负荷只查本人任务，归属人 = 当前登录人")
    void self_memberTasksSelfQuery_passesOwnerId() {
        try {
            enableSelfScope();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        login(SELF_USER, 10L);
        when(workbenchMapper.selectMemberTasks(anyLong(), any())).thenReturn(List.of());

        List<MemberTaskRespVO> mine = service.getMemberTasks(SELF_USER);
        assertTrue(mine.isEmpty());
        verify(workbenchMapper).selectMemberTasks(SELF_USER, null);
    }

    @Test
    @DisplayName("SELF：工作台聚合 SQL 透传 selfOnly=true + ownerId=本人，deptIds=null（不退化为部门子树）")
    void self_workbenchPassesOwnerIdNotDept() {
        try {
            enableSelfScope();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        login(SELF_USER, 10L);

        StatsWorkbenchRespVO resp = service.getWorkbench();

        assertNotNull(resp);
        // 今日新客查询：SELF 分支必须带 ownerId 与 selfOnly，且不按部门 IN
        verify(workbenchMapper).selectCustomerDayPair(
                any(), any(), any(), org.mockito.ArgumentMatchers.isNull(), eq(true), eq(SELF_USER));
        // 回款（无归属人列）SELF 下不下发 SQL
        verify(workbenchMapper, never()).selectReceiptDayPair(any(), any(), any(), any());
        assertFalse(resp.getPipeline() != null && resp.getToday().getNewCustomers() < 0);
    }
}
