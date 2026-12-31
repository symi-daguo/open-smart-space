/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import java.util.List;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.*;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerService;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 项目施工
 *
 * 端点分组：
 *   项目 CRUD          /saas/project/{create,update,delete,delete-list,get,page}
 *   施工矩阵           GET  /saas/project/matrix
 *   单格改状态         PUT  /saas/project/task/update-status
 *   我的待办           GET  /saas/project/my-tasks
 */
@Tag(name = "管理后台 - 项目施工")
@RestController
@RequestMapping("/saas/project")
@Validated
public class ProjectController {

    @Resource
    private ProjectService projectService;
    @Resource
    private CustomerService customerService;

    @PostMapping("/create")
    @Operation(summary = "创建项目", description = "创建后自动按模板生成 8 阶段 × 5 操作的施工任务")
    @PreAuthorize("@ss.hasPermission('saas:project:create')")
    public CommonResult<Long> createProject(@Valid @RequestBody ProjectSaveReqVO createReqVO) {
        return success(projectService.createProject(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改项目", description = "只改计划信息，不动已生成的施工任务")
    @PreAuthorize("@ss.hasPermission('saas:project:update')")
    public CommonResult<Boolean> updateProject(@Valid @RequestBody ProjectSaveReqVO updateReqVO) {
        projectService.updateProject(updateReqVO);
        return success(true);
    }

    @PutMapping("/status")
    @Operation(summary = "流转项目状态",
            description = "唯一允许修改 status 的入口：1 待开工 → 2 施工中 → 3 已完成；1/2 → 4 已作废；4 → 1 恢复")
    @PreAuthorize("@ss.hasPermission('saas:project:update')")
    public CommonResult<Boolean> updateProjectStatus(@Valid @RequestBody ProjectStatusUpdateReqVO reqVO) {
        projectService.updateProjectStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目", description = "连带删除该项目的全部施工任务")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:delete')")
    public CommonResult<Boolean> deleteProject(@RequestParam("id") Long id) {
        projectService.deleteProject(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除项目")
    @Parameter(name = "ids", description = "编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:delete')")
    public CommonResult<Boolean> deleteProjectList(@RequestParam("ids") List<Long> ids) {
        projectService.deleteProjectList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:query')")
    public CommonResult<ProjectRespVO> getProject(@RequestParam("id") Long id) {
        ProjectDO project = projectService.getProject(id);
        if (project == null) {
            return success(null);
        }
        ProjectRespVO respVO = BeanUtils.toBean(project, ProjectRespVO.class);
        Map<Long, Integer> progressMap = projectService.getProjectProgressMap(List.of(id));
        respVO.setProgress(progressMap.getOrDefault(id, 0));
        Long customerId = project.getCustomerId();
        respVO.setCustomerName(loadCustomerName(customerId));
        Map<Long, String> managerNames = projectService.getManagerNameMap(List.of(project.getManagerId()));
        respVO.setManagerName(managerNames.get(project.getManagerId()));
        Map<Long, TaskRespVO> nextTaskMap = projectService.getNextTaskMap(List.of(id));
        respVO.setNextTask(nextTaskMap.get(id));
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目分页", description = "带施工进度百分比与客户姓名，前端不用二次查询")
    @PreAuthorize("@ss.hasPermission('saas:project:query')")
    public CommonResult<PageResult<ProjectRespVO>> getProjectPage(@Valid ProjectPageReqVO pageReqVO) {
        PageResult<ProjectDO> pageResult = projectService.getProjectPage(pageReqVO);
        if (pageResult.getList() == null || pageResult.getList().isEmpty()) {
            return success(BeanUtils.toBean(pageResult, ProjectRespVO.class));
        }
        List<ProjectDO> projects = pageResult.getList();
        Set<Long> projectIds = new HashSet<>();
        Set<Long> managerIds = new HashSet<>();
        projects.forEach(project -> {
            projectIds.add(project.getId());
            if (project.getManagerId() != null) {
                managerIds.add(project.getManagerId());
            }
        });
        Map<Long, Integer> progressMap = projectService.getProjectProgressMap(projectIds);
        Map<Long, String> customerNames = loadCustomerNames(projects);
        Map<Long, String> managerNames = projectService.getManagerNameMap(managerIds);
        Map<Long, TaskRespVO> nextTaskMap = projectService.getNextTaskMap(projectIds);

        return success(BeanUtils.toBean(pageResult, ProjectRespVO.class, respVO -> {
            respVO.setProgress(progressMap.getOrDefault(respVO.getId(), 0));
            respVO.setCustomerName(customerNames.get(respVO.getCustomerId()));
            respVO.setManagerName(managerNames.get(respVO.getManagerId()));
            respVO.setNextTask(nextTaskMap.get(respVO.getId()));
        }));
    }

    @GetMapping("/matrix")
    @Operation(summary = "获得施工矩阵", description = "8 行（阶段）× N 列（操作）的二维看板数据，每格带任务 id 与状态")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:query')")
    public CommonResult<TaskMatrixRespVO> getTaskMatrix(@RequestParam("projectId") Long projectId) {
        return success(projectService.getTaskMatrix(projectId));
    }

    @GetMapping("/overview")
    @Operation(summary = "获得项目总览", description = "项目信息 + 任务列表 + 阶段摘要，供总览抽屉 / 卡片直达页使用")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project:query')")
    public CommonResult<ProjectOverviewRespVO> getProjectOverview(@RequestParam("projectId") Long projectId) {
        ProjectOverviewRespVO overview = projectService.getProjectOverview(projectId);
        // 客户姓名与 /get 同一口径回填；服务端不缓存、不编造
        overview.getProject().setCustomerName(loadCustomerName(overview.getProject().getCustomerId()));
        return success(overview);
    }

    @PutMapping("/task/update-status")
    @Operation(summary = "修改单个施工任务的状态", description = "矩阵里点格子后调用；状态推进时自动补开始/完成时间")
    @PreAuthorize("@ss.hasPermission('saas:project:update')")
    public CommonResult<Boolean> updateTaskStatus(@RequestParam("taskId") Long taskId,
                                                  @RequestParam("status") Integer status) {
        projectService.updateTaskStatus(taskId, status);
        return success(true);
    }

    @GetMapping("/my-tasks")
    @Operation(summary = "我的待办任务", description = "跨项目的未完工任务；不传 ownerId 时取当前登录人")
    @Parameter(name = "ownerId", description = "负责人编号，缺省为当前登录人")
    @PreAuthorize("@ss.hasPermission('saas:project:query')")
    public CommonResult<List<TaskRespVO>> getMyTasks(@RequestParam(value = "ownerId", required = false) Long ownerId) {
        Long targetOwnerId = ownerId != null ? ownerId : SecurityFrameworkUtils.getLoginUserId();
        return success(projectService.getMyTaskList(targetOwnerId));
    }

    /** 批量取客户姓名（列表页展示用），一次查询解决，避免每行查一次 */
    private Map<Long, String> loadCustomerNames(List<ProjectDO> projects) {
        Set<Long> customerIds = new HashSet<>();
        for (ProjectDO project : projects) {
            if (project.getCustomerId() != null) {
                customerIds.add(project.getCustomerId());
            }
        }
        if (customerIds.isEmpty()) {
            /*
             * 必须返回可变的 HashMap，不能用 Map.of()：
             * 调用方会直接写 `map.get(project.getCustomerId())`，
             * 而 customerId 可能是 null（项目没关联客户）。Map.of() 是不可变集合，
             * 它的 get(null) 直接抛 NPE —— 表现为「打开项目详情 500 系统异常」。
             * 这个坑是加「日历点事件直达项目」时暴露的：以前没人从这条路径打开过详情。
             */
            return new HashMap<>();
        }
        Map<Long, String> names = new HashMap<>(customerIds.size());
        for (CustomerDO customer : customerService.getCustomerList(customerIds)) {
            names.put(customer.getId(), customer.getName());
        }
        return names;
    }

    /** 单个客户姓名回填（总览 / 详情用）；无客户编号返回 null */
    private String loadCustomerName(Long customerId) {
        if (customerId == null) {
            return null;
        }
        return customerService.getCustomerList(List.of(customerId)).stream()
                .findFirst()
                .map(CustomerDO::getName)
                .orElse(null);
    }
}
