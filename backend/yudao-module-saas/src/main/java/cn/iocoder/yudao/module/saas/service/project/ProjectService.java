/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TaskMatrixRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TaskRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface ProjectService {

    /** 创建项目，同时按模板生成 8 阶段 × 5 操作的施工任务 */
    Long createProject(@Valid ProjectSaveReqVO reqVO);

    /** 修改项目（不动已生成的施工任务，避免抹掉施工进度） */
    void updateProject(@Valid ProjectSaveReqVO reqVO);

    /** 项目状态流转：状态只能走这里，通用 update 不再接受 status */
    void updateProjectStatus(Long id, Integer targetStatus);

    /** 删除项目，连带物理删除其施工任务 */
    void deleteProject(Long id);

    /** 批量删除 */
    void deleteProjectList(Collection<Long> ids);

    /** 获得项目；不存在返回 null */
    ProjectDO getProject(Long id);

    /** 分页查询 */
    PageResult<ProjectDO> getProjectPage(ProjectPageReqVO reqVO);

    /** 施工矩阵：阶段（行）× 操作（列），每格带任务 id 与状态 */
    TaskMatrixRespVO getTaskMatrix(Long projectId);

    /** 改某一格的状态；状态推进时自动补 startTime / endTime */
    void updateTaskStatus(Long taskId, Integer status);

    /** 我的待办：某负责人手上未完工的任务（跨项目） */
    List<TaskRespVO> getMyTaskList(Long ownerId);

    /** 批量算项目进度（0-100），key=项目编号；用于分页列表补 progress，避免 N+1 */
    Map<Long, Integer> getProjectProgressMap(Collection<Long> projectIds);

    /**
     * 批量取各项目的下一项待办：未完成（status &lt; 2）任务里按 stageSort / actionSort 最前的一条；
     * 无未完成任务的项目不出现在返回 Map 中。避免卡片逐行查任务（N+1）。
     */
    Map<Long, TaskRespVO> getNextTaskMap(Collection<Long> projectIds);

    /** 批量取项目经理姓名，key=用户编号；查不到的用户不在 Map 中返回 */
    Map<Long, String> getManagerNameMap(Collection<Long> managerIds);

    /** 项目总览：项目信息 + 任务列表 + 阶段摘要（含下一项待办） */
    ProjectOverviewRespVO getProjectOverview(Long projectId);
}
