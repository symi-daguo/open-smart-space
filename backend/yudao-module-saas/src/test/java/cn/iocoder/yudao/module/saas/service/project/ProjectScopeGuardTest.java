/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTaskMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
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

import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.PROJECT_DEPT_FORBIDDEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目 / 任务跨门店读写的部门归属校验回归测试。
 *
 * <p>不连库、不起 Spring：登录人挂在 10 号部门；构造 20 号部门的数据，
 * 验证直链读 / 写一律抛业务错误码 {@code PROJECT_DEPT_FORBIDDEN}，同部门放行。</p>
 */
@ExtendWith(MockitoExtension.class)
class ProjectScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private ProjectTaskMapper projectTaskMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @InjectMocks
    private ProjectServiceImpl service;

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

    private static ProjectDO project(Long id, Long deptId) {
        ProjectDO p = new ProjectDO();
        p.setId(id);
        p.setDeptId(deptId);
        p.setName("项目-" + id);
        p.setStatus(2);
        return p;
    }

    private static ProjectTaskDO task(Long id, Long projectId, Integer status) {
        ProjectTaskDO t = new ProjectTaskDO();
        t.setId(id);
        t.setProjectId(projectId);
        t.setStatus(status);
        return t;
    }

    @Test
    @DisplayName("getProject：跨门店项目直链读取 → 抛 PROJECT_DEPT_FORBIDDEN，不返回数据")
    void getProject_crossDept_forbidden() {
        when(projectMapper.selectById(201L)).thenReturn(project(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getProject(201L));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getProject：同部门项目正常返回，不削弱原有读取行为")
    void getProject_sameDept_allowed() {
        ProjectDO mine = project(101L, OWN_DEPT);
        when(projectMapper.selectById(101L)).thenReturn(mine);

        assertSame(mine, service.getProject(101L));
    }

    @Test
    @DisplayName("getProjectOverview：跨门店总览 → 抛 PROJECT_DEPT_FORBIDDEN")
    void getProjectOverview_crossDept_forbidden() {
        when(projectMapper.selectById(201L)).thenReturn(project(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.getProjectOverview(201L));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("updateTaskStatus：改跨门店项目下的任务状态 → 抛 PROJECT_DEPT_FORBIDDEN，不落库")
    void updateTaskStatus_crossDept_forbidden() {
        when(projectTaskMapper.selectById(4001L)).thenReturn(task(4001L, 201L, 0));
        when(projectMapper.selectById(201L)).thenReturn(project(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.updateTaskStatus(4001L, 1));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
        verify(projectTaskMapper, never()).updateById(any(ProjectTaskDO.class));
    }

    @Test
    @DisplayName("deleteProjectList：批量删除命中跨门店项目 → 拒绝，不执行任何删除")
    void deleteProjectList_crossDept_forbidden() {
        when(projectMapper.selectByIds(any())).thenReturn(List.of(project(201L, OTHER_DEPT)));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.deleteProjectList(List.of(201L)));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
        verify(projectTaskMapper, never()).deleteByProjectIds(any());
        verify(projectMapper, never()).deleteByIds(any());
    }

    @Test
    @DisplayName("getMyTaskList：只返回可见部门项目下的任务，范围外项目任务被过滤")
    void getMyTaskList_filtersInvisibleProjects() {
        ProjectDO visible = project(101L, OWN_DEPT);
        ProjectDO invisible = project(202L, OTHER_DEPT);
        when(projectTaskMapper.selectListByOwnerIdAndUnfinished(99L)).thenReturn(List.of(
                task(1L, 101L, 0),
                task(2L, 202L, 0)));
        when(projectMapper.selectByIds(any())).thenReturn(List.of(visible, invisible));

        var result = service.getMyTaskList(99L);
        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
        assertTrue(result.stream().noneMatch(t -> Long.valueOf(202L).equals(t.getProjectId())));
    }
}
