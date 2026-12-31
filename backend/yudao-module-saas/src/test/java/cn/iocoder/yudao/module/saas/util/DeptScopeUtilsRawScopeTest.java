/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link DeptScopeUtils#resolveRawDeptScope()} 回归测试：
 * 不连库、不起 Spring，只验证范围解析契约：
 * 超管不限返回 null；DEPT_SUB / SELF 返回本部门子树非空列表；
 * 未挂部门收束到 dept 0 子树；任何分支都不出空 IN 列表、也不放开全租户。
 */
class DeptScopeUtilsRawScopeTest {

    private SecurityFrameworkService security;

    @BeforeEach
    void setUp() throws Exception {
        security = mock(SecurityFrameworkService.class);
        // 默认：非超管、无 SELF 角色
        when(security.hasAnyRoles(any())).thenReturn(false);
        inject("securityFrameworkService", security);
        inject("deptTreeService", null);
        inject("scopeCache", null);
        inject("selfScopeRoles", Collections.emptySet());
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        // 清空静态注入，避免串到其他测试
        inject("securityFrameworkService", null);
        inject("deptTreeService", null);
        inject("scopeCache", null);
        inject("selfScopeRoles", Collections.emptySet());
    }

    /** DeptScopeUtils 的静态字段由 Spring setter 写入；测试无实例，直接反射注入静态字段 */
    private static void inject(String name, Object value) throws Exception {
        Field field = DeptScopeUtils.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private void loginAs(Long deptId) {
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
    @DisplayName("ALL 超管且未传筛选部门 → 返回 null（不限，行为不变）")
    void rawScope_superAdmin_noFilter_returnsNull() {
        when(security.hasAnyRoles("super_admin")).thenReturn(true);
        loginAs(10L);

        assertNull(DeptScopeUtils.resolveRawDeptScope());
        assertNull(DeptScopeUtils.resolveRawDeptScope(null));
    }

    @Test
    @DisplayName("ALL 超管传了筛选部门 → 按该部门子树收束，非空")
    void rawScope_superAdmin_withFilter_returnsSubtree() {
        when(security.hasAnyRoles("super_admin")).thenReturn(true);
        loginAs(10L);

        List<Long> scope = DeptScopeUtils.resolveRawDeptScope(5L);
        assertNotNull(scope);
        assertFalse(scope.isEmpty());
        assertEquals(List.of(5L), scope);
    }

    @Test
    @DisplayName("DEPT_SUB → 返回本部门子树（含自身），非空")
    void rawScope_deptSub_returnsOwnSubtree() {
        loginAs(10L);

        List<Long> scope = DeptScopeUtils.resolveRawDeptScope();
        assertNotNull(scope);
        assertFalse(scope.isEmpty());
        assertEquals(List.of(10L), scope);
    }

    @Test
    @DisplayName("SELF 不再退化为部门子树：deptIds=null，带 selfOnly + ownerId 归属人收窄")
    void rawScope_self_notDegradedToDeptSubtree() throws Exception {
        inject("selfScopeRoles", Collections.singleton("sales"));
        when(security.hasAnyRoles("sales")).thenReturn(true);
        loginAs(10L);

        // 部门列表为 null：SELF 不走部门 IN 条件，改由归属人列收窄
        assertNull(DeptScopeUtils.resolveRawDeptScope());
        DeptScopeUtils.RawScope raw = DeptScopeUtils.resolveRawScope();
        assertTrue(raw.selfOnly());
        assertEquals(99L, raw.ownerId());
        assertNull(raw.deptIds());
    }

    @Test
    @DisplayName("账号未挂部门 → 收束到 dept 0 子树，绝不放开全租户，列表非空")
    void rawScope_noDept_fallsBackToDeptZero() {
        loginAs(null);

        List<Long> scope = DeptScopeUtils.resolveRawDeptScope();
        assertNotNull(scope);
        assertFalse(scope.isEmpty(), "未挂部门也不能返回空 IN 列表");
        assertEquals(List.of(0L), scope);
    }

    @Test
    @DisplayName("resolveScopeDeptId：ALL 超管未传返回 null，传部门返回该部门")
    void resolveScopeDeptId_superAdmin() {
        when(security.hasAnyRoles("super_admin")).thenReturn(true);
        loginAs(10L);

        assertNull(DeptScopeUtils.resolveScopeDeptId(null));
        assertEquals(5L, DeptScopeUtils.resolveScopeDeptId(5L));
    }

    @Test
    @DisplayName("resolveScopeDeptId：未挂部门非 ALL 无论传不传 deptId，都收束到 dept 0 子树根")
    void resolveScopeDeptId_noDept_returnsZero() {
        loginAs(null);

        assertEquals(0L, DeptScopeUtils.resolveScopeDeptId(null));
        assertEquals(0L, DeptScopeUtils.resolveScopeDeptId(777L));
    }

    @Test
    @DisplayName("resolveScopeDeptId：DEPT_SUB 不传返回本部门，传范围外收束回本部门")
    void resolveScopeDeptId_deptSub_collapsesToOwn() {
        loginAs(10L);

        assertEquals(10L, DeptScopeUtils.resolveScopeDeptId(null));
        assertEquals(10L, DeptScopeUtils.resolveScopeDeptId(999L));
        assertEquals(10L, DeptScopeUtils.resolveScopeDeptId(10L));
    }

    @Test
    @DisplayName("DEPT_SUB / 未挂部门不返回空部门列表（防止 SQL IN ()）；SELF 部门列表为 null")
    void rawScope_neverEmptyList() throws Exception {
        loginAs(10L);
        assertFalse(DeptScopeUtils.resolveRawDeptScope().isEmpty());

        loginAs(null);
        assertFalse(DeptScopeUtils.resolveRawDeptScope().isEmpty());

        inject("selfScopeRoles", Collections.singleton("sales"));
        when(security.hasAnyRoles("sales")).thenReturn(true);
        loginAs(10L);
        // SELF 不走部门列表：deptIds=null，归属人收窄在 resolveRawScope()
        assertNull(DeptScopeUtils.resolveRawDeptScope());
        assertTrue(DeptScopeUtils.resolveRawScope().selfOnly());
    }
}
