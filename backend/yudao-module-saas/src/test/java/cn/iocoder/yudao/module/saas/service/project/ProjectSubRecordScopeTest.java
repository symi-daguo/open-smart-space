/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectAcceptanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDispatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectInspectionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.InspectionIssueMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectAcceptanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectDispatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectInspectionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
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

import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.PROJECT_DEPT_FORBIDDEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目子记录（验收 / 派工 / 巡检）锚点部门守卫回归测试（v1.1.2）：
 * 按 id 直读跨门店项目抛 PROJECT_DEPT_FORBIDDEN；分页按项目锚点部门子树收束。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectSubRecordScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;
    private static final Long OTHER_PROJECT = 7L;

    @Mock
    private ProjectAcceptanceMapper acceptanceMapper;
    @Mock
    private ProjectDispatchMapper dispatchMapper;
    @Mock
    private ProjectInspectionMapper inspectionMapper;
    @Mock
    private InspectionIssueMapper issueMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private ProjectAcceptanceServiceImpl acceptanceService;
    @InjectMocks
    private ProjectDispatchServiceImpl dispatchService;
    @InjectMocks
    private ProjectInspectionServiceImpl inspectionService;

    @BeforeEach
    void setUp() throws Exception {
        when(securityFrameworkService.hasAnyRoles(any())).thenReturn(false);
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, securityFrameworkService);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());

        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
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

    private static ProjectDO otherProject() {
        ProjectDO p = new ProjectDO();
        p.setId(OTHER_PROJECT);
        p.setDeptId(OTHER_DEPT);
        return p;
    }

    @Test
    @DisplayName("验收单：跨门店项目直读 → PROJECT_DEPT_FORBIDDEN")
    void acceptance_crossDept_forbidden() {
        ProjectAcceptanceDO record = new ProjectAcceptanceDO();
        record.setId(1L);
        record.setProjectId(OTHER_PROJECT);
        when(acceptanceMapper.selectById(1L)).thenReturn(record);
        when(projectMapper.selectById(OTHER_PROJECT)).thenReturn(otherProject());

        ServiceException ex = assertThrows(ServiceException.class, () -> acceptanceService.getAcceptance(1L));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("派工单：跨门店项目直读 → PROJECT_DEPT_FORBIDDEN")
    void dispatch_crossDept_forbidden() {
        ProjectDispatchDO record = new ProjectDispatchDO();
        record.setId(1L);
        record.setProjectId(OTHER_PROJECT);
        when(dispatchMapper.selectById(1L)).thenReturn(record);
        when(projectMapper.selectById(OTHER_PROJECT)).thenReturn(otherProject());

        ServiceException ex = assertThrows(ServiceException.class, () -> dispatchService.getDispatch(1L));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("巡检单：跨门店项目直读 → PROJECT_DEPT_FORBIDDEN")
    void inspection_crossDept_forbidden() {
        ProjectInspectionDO record = new ProjectInspectionDO();
        record.setId(1L);
        record.setProjectId(OTHER_PROJECT);
        when(inspectionMapper.selectById(1L)).thenReturn(record);
        when(projectMapper.selectById(OTHER_PROJECT)).thenReturn(otherProject());

        ServiceException ex = assertThrows(ServiceException.class, () -> inspectionService.getInspection(1L));
        assertEquals(PROJECT_DEPT_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("验收单分页：按项目锚点部门子树收束")
    void acceptancePage_scopedToOwnSubtree() {
        when(acceptanceMapper.selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false)))
                .thenReturn(new PageResult<ProjectAcceptanceDO>(Collections.emptyList(), 0L));

        acceptanceService.getAcceptancePage(new ProjectAcceptancePageReqVO());
        verify(acceptanceMapper).selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false));
    }

    @Test
    @DisplayName("派工单分页：按项目锚点部门子树收束")
    void dispatchPage_scopedToOwnSubtree() {
        when(dispatchMapper.selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false)))
                .thenReturn(new PageResult<ProjectDispatchDO>(Collections.emptyList(), 0L));

        dispatchService.getDispatchPage(new ProjectDispatchPageReqVO());
        verify(dispatchMapper).selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false));
    }

    @Test
    @DisplayName("巡检单分页：按项目锚点部门子树收束")
    void inspectionPage_scopedToOwnSubtree() {
        when(inspectionMapper.selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false)))
                .thenReturn(new PageResult<ProjectInspectionDO>(Collections.emptyList(), 0L));

        inspectionService.getInspectionPage(new ProjectInspectionPageReqVO());
        verify(inspectionMapper).selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false));
    }
}
