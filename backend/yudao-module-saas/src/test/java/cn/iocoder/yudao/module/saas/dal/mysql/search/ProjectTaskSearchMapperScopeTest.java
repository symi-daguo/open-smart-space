/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.search;

import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 任务全局搜索的部门范围回归测试。
 *
 * <p>不连库：用匿名实现捕获默认方法透传给 {@code selectByKeyword} 的部门范围参数，
 * 并反射校验 SQL 脚本里确实经所属项目 {@code prj_project.dept_id} 收束，
 * 证明跨门店任务不会被搜出来。</p>
 */
class ProjectTaskSearchMapperScopeTest {

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        inject("securityFrameworkService", null);
        inject("deptTreeService", null);
        inject("scopeCache", null);
        inject("selfScopeRoles", Collections.emptySet());
    }

    private static void inject(String name, Object value) throws Exception {
        Field field = DeptScopeUtils.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private static class Captured {
        Collection<Long> deptIds;
        boolean selfOnly;
        Long ownerId;
    }

    @Test
    @DisplayName("默认方法把数据范围部门列表透传给底层查询；未挂部门收束到 dept 0，非空")
    void searchByKeyword_passesDeptScope() {
        Captured captured = new Captured();
        ProjectTaskSearchMapper mapper = new ProjectTaskSearchMapper() {
            @Override
            public List<ProjectTaskDO> selectByKeyword(Collection<Long> deptIds, boolean selfOnly, Long ownerId, String kw, int limit) {
                captured.deptIds = deptIds;
                captured.selfOnly = selfOnly;
                captured.ownerId = ownerId;
                return List.of();
            }
        };

        // 无登录上下文（非超管、未挂部门）：范围应为 dept 0 子树
        mapper.searchByKeyword("管线", 10);
        assertEquals(List.of(0L), List.copyOf(captured.deptIds));
        assertTrue(!captured.selfOnly);
    }

    @Test
    @DisplayName("SELF 路径透传 selfOnly + ownerId，SQL 按 t.owner_id 收窄而非放开全租户")
    void searchByKeyword_selfScope_passesOwnerFilter() throws Exception {
        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        when(security.hasAnyRoles(any())).thenReturn(false);
        when(security.hasAnyRoles("sales")).thenReturn(true);
        inject("securityFrameworkService", security);
        inject("deptTreeService", null);
        inject("scopeCache", null);
        inject("selfScopeRoles", Collections.singleton("sales"));
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, "10");
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));

        Captured captured = new Captured();
        ProjectTaskSearchMapper mapper = new ProjectTaskSearchMapper() {
            @Override
            public List<ProjectTaskDO> selectByKeyword(Collection<Long> deptIds, boolean selfOnly, Long ownerId, String kw, int limit) {
                captured.deptIds = deptIds;
                captured.selfOnly = selfOnly;
                captured.ownerId = ownerId;
                return List.of();
            }
        };
        mapper.searchByKeyword("管线", 10);
        assertNull(captured.deptIds);
        assertTrue(captured.selfOnly);
        assertEquals(99L, captured.ownerId);
    }

    @Test
    @DisplayName("SQL 脚本经 prj_project 关联过滤 dept_id，参数绑定而非拼接")
    void sqlScript_filtersByProjectDept() throws NoSuchMethodException {
        Method method = ProjectTaskSearchMapper.class.getMethod(
                "selectByKeyword", Collection.class, boolean.class, Long.class, String.class, int.class);
        Select select = method.getAnnotation(Select.class);
        assertNotNull(select);
        String sql = String.join(" ", select.value());

        assertTrue(sql.contains("JOIN prj_project p"), "任务必须 JOIN 所属项目再按项目部门过滤");
        assertTrue(sql.contains("p.dept_id IN"), "项目部门条件必须落在 prj_project.dept_id 上");
        assertTrue(sql.contains("#{did}"), "部门 id 必须走 #{} 参数绑定，不得拼接不可信 SQL");
        assertTrue(sql.contains("t.project_id"), "任务归属项目关联条件存在");
        assertTrue(sql.contains("t.owner_id = #{ownerId}"), "SELF 必须按任务负责人收窄");
        assertTrue(sql.contains("selfOnly"), "SELF 分支必须显式存在");
    }
}
