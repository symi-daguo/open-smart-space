/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TaskRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTaskMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 项目总览 / 卡片回填逻辑单测：不连库、不起 Spring，只覆盖
 * 下一项待办选取、阶段摘要计数、批量回填三条纯逻辑链路。
 */
@ExtendWith(MockitoExtension.class)
class ProjectOverviewServiceImplTest {

    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private ProjectTaskMapper projectTaskMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @InjectMocks
    private ProjectServiceImpl service;

    /** 登录人挂在 10 号部门：项目部门校验按同部门通过 */
    @BeforeEach
    void setUpSecurityContext() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, "10");
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    @AfterEach
    void tearDownSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static ProjectTaskDO task(Long id, Long projectId, String stageName, Integer stageSort,
                                       String action, Integer actionSort, Integer status) {
        ProjectTaskDO task = new ProjectTaskDO();
        task.setId(id);
        task.setProjectId(projectId);
        task.setStageName(stageName);
        task.setStageSort(stageSort);
        task.setAction(action);
        task.setActionSort(actionSort);
        task.setStatus(status);
        return task;
    }

    // ==================== 纯逻辑：下一项待办 ====================

    @Test
    @DisplayName("selectNextTask：未完成任务按 stageSort / actionSort 取最前一条，已完成的排除")
    void selectNextTask_picksFirstUnfinishedInOrder() {
        List<ProjectTaskDO> tasks = List.of(
                task(3L, 1L, "设备安装", 5, "完工", 3, 2),   // 已完成，排除
                task(1L, 1L, "深化设计", 1, "派工", 1, 1),
                task(2L, 1L, "管线敷设", 3, "开工", 2, 0),
                task(4L, 1L, "深化设计", 1, "开工", 2, 0)
        );

        ProjectTaskDO next = ProjectServiceImpl.selectNextTask(tasks);
        assertNotNull(next);
        assertEquals(1L, next.getId());

        // 全部已完成 → null
        ProjectTaskDO done = task(9L, 1L, "深化设计", 1, "派工", 1, 3);
        assertNull(ProjectServiceImpl.selectNextTask(List.of(done)));
        assertNull(ProjectServiceImpl.selectNextTask(List.of()));
    }

    // ==================== 纯逻辑：阶段摘要 ====================

    @Test
    @DisplayName("buildStageSummary：总数 / 已完成 / 进行中 / 未开始 / 下一项待办计数正确")
    void buildStageSummary_countsByStage() {
        List<ProjectTaskDO> tasks = List.of(
                task(1L, 1L, "深化设计", 1, "派工", 1, 0),
                task(2L, 1L, "深化设计", 1, "开工", 2, 1),
                task(3L, 1L, "深化设计", 1, "完工", 3, 2),
                task(4L, 1L, "深化设计", 1, "验收", 4, 3),
                task(5L, 1L, "深化设计", 1, "签字", 5, 4),
                task(6L, 1L, "技术交底", 2, "派工", 1, 2)
        );

        List<ProjectOverviewRespVO.StageSummary> summary = ProjectServiceImpl.buildStageSummary(tasks);
        assertEquals(2, summary.size());

        ProjectOverviewRespVO.StageSummary first = summary.get(0);
        assertEquals("深化设计", first.getStageName());
        assertEquals(5, first.getTotalCount());
        assertEquals(3, first.getFinishedCount());   // 2 / 3 / 4
        assertEquals(1, first.getInProgressCount());  // 1
        assertEquals(1, first.getPendingCount());     // 0
        assertNotNull(first.getNextTask());
        assertEquals("派工", first.getNextTask().getAction());

        ProjectOverviewRespVO.StageSummary second = summary.get(1);
        assertEquals("技术交底", second.getStageName());
        assertEquals(1, second.getTotalCount());
        assertEquals(1, second.getFinishedCount());
        assertNull(second.getNextTask());
    }

    // ==================== Mock Mapper：批量回填 ====================

    @Test
    @DisplayName("getNextTaskMap：批量按项目分组，全完成的项目不进 Map")
    void getNextTaskMap_batchesByProject() {
        when(projectTaskMapper.selectListByProjectIds(any())).thenReturn(List.of(
                task(1L, 101L, "深化设计", 1, "派工", 1, 1),
                task(2L, 101L, "管线敷设", 3, "开工", 2, 0),
                task(3L, 101L, "深化设计", 1, "完工", 3, 2),
                task(4L, 102L, "设备安装", 5, "完工", 3, 3)
        ));

        Map<Long, TaskRespVO> nextTaskMap = service.getNextTaskMap(List.of(101L, 102L));
        assertEquals(1, nextTaskMap.size());
        TaskRespVO next = nextTaskMap.get(101L);
        assertNotNull(next);
        assertEquals(1L, next.getId());
        assertTrue(nextTaskMap.get(102L) == null);
    }

    @Test
    @DisplayName("getProjectOverview：回填进度 / 经理名 / 下一项待办 / 阶段摘要，不编造封面")
    void getProjectOverview_assemblesCorrectly() {
        ProjectDO project = new ProjectDO();
        project.setId(201L);
        project.setName("大锅小区全屋智能");
        project.setManagerId(77L);
        project.setStatus(2);
        project.setDeptId(10L);

        when(projectMapper.selectById(201L)).thenReturn(project);
        when(projectTaskMapper.selectListByProjectId(201L)).thenReturn(List.of(
                task(1L, 201L, "深化设计", 1, "派工", 1, 0),
                task(2L, 201L, "深化设计", 1, "开工", 2, 2),
                task(3L, 201L, "技术交底", 2, "派工", 1, 1)
        ));
        // 进度计算复用同一批任务
        when(projectTaskMapper.selectListByProjectIds(any())).thenReturn(List.of(
                task(1L, 201L, "深化设计", 1, "派工", 1, 0),
                task(2L, 201L, "深化设计", 1, "开工", 2, 2),
                task(3L, 201L, "技术交底", 2, "派工", 1, 1)
        ));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(77L);
        user.setNickname("张工");
        when(adminUserApi.getUserMap(Set.of(77L))).thenReturn(Map.of(77L, user));

        ProjectOverviewRespVO overview = service.getProjectOverview(201L);
        assertNotNull(overview);
        assertEquals("张工", overview.getProject().getManagerName());
        assertEquals(3, overview.getTasks().size());
        assertEquals(2, overview.getStageSummary().size());
        assertNotNull(overview.getNextTask());
        assertEquals("派工", overview.getNextTask().getAction());
        // 进度：1 / 3 已完成 ≈ 33
        assertEquals(33, overview.getProject().getProgress());
        // 无真实缩略图字段 → 封面保持 null，前端兜底
        assertNull(overview.getProject().getCoverUrl());
    }
}
