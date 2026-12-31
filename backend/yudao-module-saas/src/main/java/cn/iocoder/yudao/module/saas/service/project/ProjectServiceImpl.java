/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import java.util.List;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TaskMatrixRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TaskRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTemplateDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTaskMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.*;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

/**
 * 项目 Service 实现
 *
 * 本模块最有价值的一件事：建项目时一次性把「8 阶段 × 5 操作 = 40 条任务」铺出来。
 * 施工进度的真相在 prj_task 里，项目表只存计划信息 —— 这样「今天谁该去哪干活」
 * 才能只查一张表得出答案。
 */
@Service
@Validated
@Slf4j
public class ProjectServiceImpl implements ProjectService {

    /** 5 个标准操作，顺序即矩阵列序；status 默认 0（派工/待开始） */
    private static final String[] DEFAULT_ACTIONS = {"派工", "开工", "完工", "验收", "签字"};

    /** 8 个标准施工节点，顺序即矩阵行序 */
    private static final String[] DEFAULT_STAGES = {
            "深化设计", "技术交底", "管线敷设", "现场勘查",
            "设备安装", "系统调试", "验收交付", "售后维护"
    };

    /** 任务状态上限：4 已归档 */
    private static final int TASK_STATUS_MAX = 4;
    /** 状态 >= 2 视为「已完成」（完工 / 已验收 / 已归档），用于算进度 */
    private static final int TASK_STATUS_FINISHED = 2;

    private static final DateTimeFormatter NO_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private ProjectTaskMapper projectTaskMapper;
    @Resource
    private ProjectTemplateService projectTemplateService;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private EleContractMapper eleContractMapper;
    @Resource
    private VoucherMapper voucherMapper;
    @Resource
    private AdminUserApi adminUserApi;

    // ==================== 项目 CRUD ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProject(ProjectSaveReqVO reqVO) {
        validateProjectForSave(reqVO, null);

        // 显式白名单：只落 VO 暴露的计划字段。
        // contractId / status / signStatus 由签约链路与状态机接口独占，通用创建不得改写。
        ProjectDO project = toProject(reqVO);
        project.setId(null);
        // 项目编号由服务端生成，前端传什么都不认
        project.setProjectNo(generateProjectNo());
        project.setStatus(1);
        projectMapper.insert(project);

        // 关键一步：铺施工矩阵
        generateTasks(project);
        return project.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProject(ProjectSaveReqVO reqVO) {
        ProjectDO exists = validateProjectExists(reqVO.getId());
        assertProjectDept(exists.getDeptId());
        validateProjectForSave(reqVO, reqVO.getId());

        ProjectDO updateObj = toProject(reqVO);
        updateObj.setId(reqVO.getId());
        // 编号不允许改：改了会让现场打印的工单、对外的编号全部对不上
        updateObj.setProjectNo(null);
        projectMapper.updateById(updateObj);
        // 刻意不重新生成任务：重生成会把已有的施工进度抹成 0，
        // 换模板这种需求应该走「新增项目」而不是改老项目。
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProjectStatus(Long id, Integer targetStatus) {
        ProjectDO project = validateProjectExists(id);
        assertProjectDept(project.getDeptId());
        if (targetStatus == null || targetStatus < 1 || targetStatus > 4) {
            throw exception(PROJECT_STATUS_INVALID);
        }
        int current = project.getStatus() == null ? 1 : project.getStatus();
        if (current == targetStatus) {
            return;
        }
        if (!isAllowedStatusTransition(current, targetStatus)) {
            throw exception(PROJECT_STATUS_TRANSITION_FORBIDDEN,
                    statusLabel(current), statusLabel(targetStatus));
        }
        ProjectDO updateObj = new ProjectDO();
        updateObj.setId(id);
        updateObj.setStatus(targetStatus);
        projectMapper.updateById(updateObj);
        log.info("[updateProjectStatus][项目({}) 状态 {} → {}]", id, current, targetStatus);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProject(Long id) {
        ProjectDO project = validateProjectExists(id);
        assertProjectDept(project.getDeptId());
        assertProjectDeletable(project);
        // 任务没有 deleted 列，只能物理删；不删会变成「项目没了但待办里还有活」的孤儿
        projectTaskMapper.deleteByProjectId(id);
        projectMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProjectList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        // 批量删除也要逐行校验部门归属与下游引用：单删拦住、批删漏过等于没拦
        for (ProjectDO project : projectMapper.selectByIds(ids)) {
            assertProjectDept(project.getDeptId());
            assertProjectDeletable(project);
        }
        projectTaskMapper.deleteByProjectIds(ids);
        projectMapper.deleteByIds(ids);
    }

    @Override
    public ProjectDO getProject(Long id) {
        ProjectDO project = id == null ? null : projectMapper.selectById(id);
        if (project == null) {
            return null;
        }
        assertProjectDept(project.getDeptId());
        return project;
    }

    @Override
    public PageResult<ProjectDO> getProjectPage(ProjectPageReqVO reqVO) {
        // 数据范围收束：不传 deptId 时限定到本部门（完整度审查 Must fix #1）
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return projectMapper.selectPage(reqVO);
    }

    // ==================== 施工矩阵 ====================

    @Override
    public TaskMatrixRespVO getTaskMatrix(Long projectId) {
        ProjectDO project = validateProjectExists(projectId);
        assertProjectDept(project.getDeptId());
        List<ProjectTaskDO> tasks = projectTaskMapper.selectListByProjectId(projectId);

        TaskMatrixRespVO resp = new TaskMatrixRespVO();
        resp.setProjectId(projectId);
        resp.setProjectName(project.getName());
        resp.setTotalCount(tasks.size());

        // 列头：所有任务里出现过的操作，按 action_sort 升序去重
        List<String> actions = new ArrayList<>();
        tasks.stream()
                .sorted(Comparator.comparingInt(t -> t.getActionSort() == null ? Integer.MAX_VALUE : t.getActionSort()))
                .forEach(t -> {
                    if (t.getAction() != null && !actions.contains(t.getAction())) {
                        actions.add(t.getAction());
                    }
                });
        resp.setActions(actions);

        // 行：按 stage_name 归组（SQL 已按 stage_sort 排好，LinkedHashMap 保序）
        Map<String, List<ProjectTaskDO>> grouped = new LinkedHashMap<>();
        for (ProjectTaskDO task : tasks) {
            grouped.computeIfAbsent(task.getStageName(), key -> new ArrayList<>()).add(task);
        }

        List<TaskMatrixRespVO.Stage> stages = new ArrayList<>(grouped.size());
        for (Map.Entry<String, List<ProjectTaskDO>> entry : grouped.entrySet()) {
            List<ProjectTaskDO> stageTasks = entry.getValue();
            Map<String, ProjectTaskDO> byAction = new HashMap<>();
            for (ProjectTaskDO task : stageTasks) {
                byAction.put(task.getAction(), task);
            }
            TaskMatrixRespVO.Stage stage = new TaskMatrixRespVO.Stage();
            stage.setStageName(entry.getKey());
            stage.setStageSort(stageTasks.get(0).getStageSort());
            // 逐列对齐：缺格补一个空任务，否则前端会把「完工」画到第 2 列造成错位
            List<TaskRespVO> row = new ArrayList<>(actions.size());
            for (int i = 0; i < actions.size(); i++) {
                String action = actions.get(i);
                ProjectTaskDO task = byAction.get(action);
                if (task != null) {
                    row.add(BeanUtils.toBean(task, TaskRespVO.class));
                } else {
                    TaskRespVO empty = new TaskRespVO();
                    empty.setProjectId(projectId);
                    empty.setProjectName(project.getName());
                    empty.setStageName(entry.getKey());
                    empty.setStageSort(stage.getStageSort());
                    empty.setAction(action);
                    empty.setActionSort(i + 1);
                    empty.setStatus(0);
                    row.add(empty);
                }
            }
            stage.setTasks(row);
            stages.add(stage);
        }
        resp.setStages(stages);

        int finished = (int) tasks.stream()
                .filter(t -> t.getStatus() != null && t.getStatus() >= TASK_STATUS_FINISHED)
                .count();
        resp.setFinishedCount(finished);
        resp.setProgress(calcProgress(finished, tasks.size()));
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTaskStatus(Long taskId, Integer status) {
        ProjectTaskDO task = projectTaskMapper.selectById(taskId);
        if (task == null) {
            throw exception(PROJECT_TASK_NOT_EXISTS);
        }
        // 任务归属项目：按项目部门收束，跨门店任务不可改状态
        ProjectDO project = task.getProjectId() == null ? null : projectMapper.selectById(task.getProjectId());
        if (project == null) {
            throw exception(PROJECT_TASK_NOT_EXISTS);
        }
        assertProjectDept(project.getDeptId());
        if (status == null || status < 0 || status > TASK_STATUS_MAX) {
            throw exception(PROJECT_TASK_STATUS_INVALID);
        }

        ProjectTaskDO updateObj = new ProjectTaskDO();
        updateObj.setId(taskId);
        updateObj.setStatus(status);
        // 打点：第一次进入「进行中」记开始，第一次进入「已完成」记完成。
        // 只补不清 —— 状态回退时保留原始时间，否则返工就把真实工期抹掉了。
        LocalDateTime now = LocalDateTime.now();
        if (status >= 1 && task.getStartTime() == null) {
            updateObj.setStartTime(now);
        }
        if (status >= TASK_STATUS_FINISHED && task.getEndTime() == null) {
            updateObj.setEndTime(now);
        }
        projectTaskMapper.updateById(updateObj);

        // 有活干了，项目就从「待开工」变「施工中」
        if (status >= 1) {
            markProjectStarted(task.getProjectId());
        }
    }

    @Override
    public List<TaskRespVO> getMyTaskList(Long ownerId) {
        if (ownerId == null) {
            return List.of();
        }
        List<ProjectTaskDO> tasks = projectTaskMapper.selectListByOwnerIdAndUnfinished(ownerId);
        if (tasks.isEmpty()) {
            return List.of();
        }
        // 一次性把项目名取回来，避免每条任务查一次项目（N+1）
        Set<Long> projectIds = new HashSet<>();
        tasks.forEach(t -> {
            if (t.getProjectId() != null) {
                projectIds.add(t.getProjectId());
            }
        });
        Map<Long, String> projectNames = new HashMap<>();
        Set<Long> invisibleProjectIds = new HashSet<>();
        for (ProjectDO project : projectMapper.selectByIds(projectIds)) {
            try {
                // 只回填可见部门项目的名称；范围外项目记入不可见集合，其任务不下发
                DeptScopeUtils.assertSameDept(project.getDeptId());
                projectNames.put(project.getId(), project.getName());
            } catch (IllegalArgumentException e) {
                invisibleProjectIds.add(project.getId());
            }
        }

        List<TaskRespVO> result = new ArrayList<>(tasks.size());
        for (ProjectTaskDO task : tasks) {
            if (task.getProjectId() != null && invisibleProjectIds.contains(task.getProjectId())) {
                continue;
            }
            TaskRespVO vo = BeanUtils.toBean(task, TaskRespVO.class);
            vo.setProjectName(projectNames.get(task.getProjectId()));
            result.add(vo);
        }
        return result;
    }

    @Override
    public Map<Long, Integer> getProjectProgressMap(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Map.of();
        }
        List<ProjectTaskDO> tasks = projectTaskMapper.selectListByProjectIds(projectIds);
        Map<Long, int[]> counter = new HashMap<>();   // [0]=总数 [1]=已完成
        for (ProjectTaskDO task : tasks) {
            int[] c = counter.computeIfAbsent(task.getProjectId(), key -> new int[2]);
            c[0]++;
            if (task.getStatus() != null && task.getStatus() >= TASK_STATUS_FINISHED) {
                c[1]++;
            }
        }
        Map<Long, Integer> result = new HashMap<>(counter.size());
        counter.forEach((projectId, c) -> result.put(projectId, calcProgress(c[1], c[0])));
        return result;
    }

    @Override
    public Map<Long, TaskRespVO> getNextTaskMap(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Map.of();
        }
        List<ProjectTaskDO> tasks = projectTaskMapper.selectListByProjectIds(projectIds);
        Map<Long, List<ProjectTaskDO>> grouped = new HashMap<>();
        for (ProjectTaskDO task : tasks) {
            if (task.getStatus() != null && task.getStatus() < TASK_STATUS_FINISHED) {
                grouped.computeIfAbsent(task.getProjectId(), key -> new ArrayList<>()).add(task);
            }
        }
        Map<Long, TaskRespVO> result = new HashMap<>(grouped.size());
        grouped.forEach((projectId, list) -> {
            ProjectTaskDO next = selectNextTask(list);
            if (next != null) {
                result.put(projectId, BeanUtils.toBean(next, TaskRespVO.class));
            }
        });
        return result;
    }

    @Override
    public Map<Long, String> getManagerNameMap(Collection<Long> managerIds) {
        if (managerIds == null || managerIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> ids = managerIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(ids);
        Map<Long, String> result = new HashMap<>(users.size());
        users.forEach((id, user) -> result.put(id, user == null ? null : user.getNickname()));
        return result;
    }

    @Override
    public ProjectOverviewRespVO getProjectOverview(Long projectId) {
        ProjectDO project = validateProjectExists(projectId);
        assertProjectDept(project.getDeptId());
        List<ProjectTaskDO> sorted = sortTasks(projectTaskMapper.selectListByProjectId(projectId));
        List<TaskRespVO> voTasks = sorted.stream()
                .map(task -> BeanUtils.toBean(task, TaskRespVO.class))
                .collect(Collectors.toList());

        ProjectRespVO resp = BeanUtils.toBean(project, ProjectRespVO.class);
        Map<Long, Integer> progressMap = getProjectProgressMap(List.of(projectId));
        resp.setProgress(progressMap.getOrDefault(projectId, 0));
        Map<Long, String> managerNames = getManagerNameMap(List.of(project.getManagerId()));
        resp.setManagerName(managerNames.get(project.getManagerId()));
        TaskRespVO nextTask = BeanUtils.toBean(selectNextTask(sorted), TaskRespVO.class);
        resp.setNextTask(nextTask);
        // coverUrl：项目 / 方案表都没有真实缩略图字段，统一保持 null，前端线稿兜底，绝不编造外链

        ProjectOverviewRespVO overview = new ProjectOverviewRespVO();
        overview.setProject(resp);
        overview.setNextTask(nextTask);
        overview.setTasks(voTasks);
        overview.setStageSummary(buildStageSummary(sorted));
        return overview;
    }

    // ==================== 任务生成 ====================

    /**
     * 按模板（或内置默认流程）生成施工任务
     *
     * 为什么逐条 insert 而不是 insertBatch：
     *   40 条单行 insert 在一个事务里，耗时在毫秒级；而 batch 走的是
     *   MP 的批处理执行器 + tenant 拦截器改写，出问题时排查成本远高于省下的几毫秒。
     *   建项目是低频操作，选「一定能跑通」的那条路。
     */
    private void generateTasks(ProjectDO project) {
        List<StageDef> stages = resolveStages(project.getTemplateId());
        List<ProjectTaskDO> tasks = new ArrayList<>(stages.size() * DEFAULT_ACTIONS.length);

        int stageSort = 1;
        for (StageDef stage : stages) {
            // 同阶段内同名操作只生成一次：uk_prj_task(project_id, stage_name, action) 会拦，
            // 这里先拦一次，避免整批插入半途失败
            Set<String> usedActions = new HashSet<>();
            int actionSort = 1;
            for (String action : stage.actions) {
                if (!usedActions.add(action)) {
                    continue;
                }
                ProjectTaskDO task = new ProjectTaskDO();
                task.setProjectId(project.getId());
                task.setStageName(stage.name);
                task.setStageSort(stageSort);
                task.setAction(action);
                task.setActionSort(actionSort);
                task.setStatus(0);                                  // 全部待开始
                task.setOwnerId(project.getManagerId());            // 默认落项目经理
                tasks.add(task);
                actionSort++;
            }
            stageSort++;
        }

        tasks.forEach(projectTaskMapper::insert);
        log.info("[generateTasks][项目({}) 生成 {} 条施工任务]", project.getId(), tasks.size());
    }

    /** 取模板的阶段配置；模板缺失 / 配置损坏时回落默认 8×5，不让建项目因为配置问题失败 */
    private List<StageDef> resolveStages(Long templateId) {
        if (templateId != null) {
            ProjectTemplateDO template = projectTemplateService.getTemplate(templateId);
            if (template != null && template.getStages() != null && !template.getStages().isBlank()) {
                List<StageDef> parsed = parseStages(template.getStages());
                if (!parsed.isEmpty()) {
                    return parsed;
                }
                log.warn("[resolveStages][模板({}) 的阶段配置无法解析，回落到默认 8×5]", templateId);
            }
        }
        return defaultStages();
    }

    /**
     * 解析 stages JSON
     *
     * 兼容两种形态（老数据是字符串数组，新配置是对象数组）：
     *   ["深化设计","施工交底",...]
     *   [{"name":"深化设计","sort":1,"actions":["派工","开工"]},...]
     */
    private List<StageDef> parseStages(String json) {
        List<Object> nodes;
        try {
            // 用 parseArray 而不是 JsonNode：只需要「数组 + 元素是字符串或含 name/actions 的对象」，
            // 反序列化成 Map/List 后判型即可，不跟 Jackson 的节点 API 版本绑定
            nodes = JsonUtils.parseArray(json, Object.class);
        } catch (Exception e) {
            log.warn("[parseStages][阶段配置不是合法 JSON]{}", json, e);
            return List.of();
        }
        if (nodes == null || nodes.isEmpty()) {
            return List.of();
        }

        List<StageDef> result = new ArrayList<>(nodes.size());
        for (Object node : nodes) {
            String name = null;
            List<String> actions = new ArrayList<>();
            if (node instanceof Map<?, ?> map) {
                Object nameValue = map.get("name");
                name = nameValue == null ? null : String.valueOf(nameValue);
                if (map.get("actions") instanceof List<?> actionList) {
                    for (Object action : actionList) {
                        if (action != null && !String.valueOf(action).isBlank()) {
                            actions.add(String.valueOf(action).trim());
                        }
                    }
                }
            } else if (node != null) {
                // 老数据：纯字符串数组，每个元素就是一个阶段名
                name = String.valueOf(node);
            }
            if (name == null || name.isBlank()) {
                continue;
            }
            if (actions.isEmpty()) {
                actions = List.of(DEFAULT_ACTIONS);
            }
            StageDef def = new StageDef();
            def.name = name.trim();
            def.actions = actions;
            result.add(def);
        }
        return result;
    }

    private List<StageDef> defaultStages() {
        List<StageDef> stages = new ArrayList<>(DEFAULT_STAGES.length);
        for (String stageName : DEFAULT_STAGES) {
            StageDef def = new StageDef();
            def.name = stageName;
            def.actions = List.of(DEFAULT_ACTIONS);
            stages.add(def);
        }
        return stages;
    }

    // ==================== 私有方法 ====================

    private ProjectDO validateProjectExists(Long id) {
        ProjectDO project = id == null ? null : projectMapper.selectById(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    /**
     * 部门归属校验：{@link DeptScopeUtils#assertSameDept} 抛的是 IllegalArgumentException，
     * 这里转成本域业务错误码 {@link ProjectErrorCode#PROJECT_DEPT_FORBIDDEN}，
     * 前端才能按业务提示处理，而不是收到裸 500「系统异常」。
     */
    private void assertProjectDept(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(PROJECT_DEPT_FORBIDDEN);
        }
    }

    private void validateProjectForSave(ProjectSaveReqVO reqVO, Long excludeId) {
        if (reqVO.getDeptId() == null) {
            throw exception(PROJECT_DEPT_REQUIRED);
        }
        // 方案与客户必须指向同一个甲方：
        // 项目挂 A 客户的方案、甲方却是 B，收款、合同、售后都会归错人。
        if (reqVO.getPlanId() != null) {
            PlanDO plan = planMapper.selectById(reqVO.getPlanId());
            if (plan == null || Boolean.TRUE.equals(plan.getIsTemplate())) {
                throw exception(PROJECT_PLAN_NOT_EXISTS);
            }
            if (plan.getCustomerId() != null) {
                if (reqVO.getCustomerId() == null) {
                    // 方案已经带客户时自动补齐，避免用户选了方案还要再选一次客户
                    reqVO.setCustomerId(plan.getCustomerId());
                } else if (!Objects.equals(plan.getCustomerId(), reqVO.getCustomerId())) {
                    throw exception(PROJECT_PLAN_CUSTOMER_MISMATCH);
                }
            }
        }
        // 同部门同名项目拦一下：现场重复建项目的后果是两边各干一半，进度都对不上
        boolean duplicated = projectMapper.selectListByName(reqVO.getDeptId(), reqVO.getName()).stream()
                .anyMatch(project -> !Objects.equals(project.getId(), excludeId));
        if (duplicated) {
            throw exception(PROJECT_NAME_DUPLICATE);
        }
    }

    /** 只复制允许通用保存的字段；contractId/status 等由专属链路维护 */
    private ProjectDO toProject(ProjectSaveReqVO reqVO) {
        ProjectDO project = new ProjectDO();
        project.setDeptId(reqVO.getDeptId());
        project.setName(reqVO.getName());
        project.setCustomerId(reqVO.getCustomerId());
        project.setPlanId(reqVO.getPlanId());
        project.setTemplateId(reqVO.getTemplateId());
        project.setManagerId(reqVO.getManagerId());
        project.setStartDate(reqVO.getStartDate());
        project.setPlanEndDate(reqVO.getPlanEndDate());
        project.setAddress(reqVO.getAddress());
        return project;
    }

    /**
     * 项目状态机：只允许业务上真实存在的流转
     *
     *   1 待开工 → 2 施工中 / 4 已作废
     *   2 施工中 → 3 已完成 / 4 已作废
     *   3 已完成 → 2 施工中（返工/补签）
     *   4 已作废 → 1 待开工（恢复）
     */
    private boolean isAllowedStatusTransition(int from, int to) {
        return switch (from) {
            case 1 -> to == 2 || to == 4;
            case 2 -> to == 3 || to == 4;
            case 3 -> to == 2;
            case 4 -> to == 1;
            default -> false;
        };
    }

    private String statusLabel(int status) {
        return switch (status) {
            case 1 -> "待开工";
            case 2 -> "施工中";
            case 3 -> "已完成";
            case 4 -> "已作废";
            default -> "未知(" + status + ")";
        };
    }

    /** 项目删除前的下游引用校验：合同 / 收款凭证任一存在都不允许删 */
    private void assertProjectDeletable(ProjectDO project) {
        Long contracts = eleContractMapper.selectCount(EleContractDO::getProjectId, project.getId());
        Long vouchers = voucherMapper.selectCount(VoucherDO::getProjectId, project.getId());
        if ((contracts != null && contracts > 0) || (vouchers != null && vouchers > 0)) {
            throw exception(PROJECT_HAS_DOWNSTREAM_REFERENCE, project.getName(), contracts, vouchers);
        }
    }

    private void markProjectStarted(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null || !Integer.valueOf(1).equals(project.getStatus())) {
            return;
        }
        ProjectDO updateObj = new ProjectDO();
        updateObj.setId(projectId);
        updateObj.setStatus(2);
        projectMapper.updateById(updateObj);
    }

    /**
     * 生成项目编号：XM + 年月日 + 4 位当日序号
     *
     * 序号取「当天最大号 + 1」，不是「总行数 % 9999 + 1」：
     * selectCount 不含逻辑删除的行，删掉中间某个项目后 count 会回退，
     * 下一次就发出一个已经用过的号 —— 两个项目编号相同，按编号查只能查到其中一个。
     *
     * 并发说明：prj_project.project_no 没有唯一索引，同一秒并发创建仍可能撞号，
     * 撞号的后果只是编号重复、不影响业务（项目以 id 为准）。
     * 真要做到不重复得上序列号表，对这个量级（日均 <100 个项目）不值得。
     */
    private String generateProjectNo() {
        String prefix = "XM" + LocalDate.now().format(NO_DATE_FMT);
        ProjectDO last = projectMapper.selectLastByProjectNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getProjectNo() != null && last.getProjectNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getProjectNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[generateProjectNo][编号后缀非数字，重置序号] projectNo={}", last.getProjectNo());
            }
        }
        if (seq > 9999) {
            // 4 位序号用完。生成 5 位会破坏前端按固定长度展示的编号，不如直接报错
            log.error("[generateProjectNo][当日项目编号已用尽] prefix={}", prefix);
            throw exception(PROJECT_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    private Integer calcProgress(int finished, int total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(finished * 100.0 / total);
    }

    // ==================== 纯逻辑（包级可见，便于单测直接覆盖） ====================

    /** 任务排序：stageSort 升序、actionSort 升序；空值排到最后，保持稳定 */
    private static Comparator<ProjectTaskDO> taskOrderComparator() {
        return Comparator
                .comparingInt((ProjectTaskDO task) -> task.getStageSort() == null ? Integer.MAX_VALUE : task.getStageSort())
                .thenComparingInt(task -> task.getActionSort() == null ? Integer.MAX_VALUE : task.getActionSort());
    }

    /** 返回按 stageSort / actionSort 排好序的任务副本（不改入参顺序） */
    static List<ProjectTaskDO> sortTasks(List<ProjectTaskDO> tasks) {
        List<ProjectTaskDO> sorted = new ArrayList<>(tasks);
        sorted.sort(taskOrderComparator());
        return sorted;
    }

    /** 取未完成（status &lt; 2）任务里排序最前的一条；没有则返回 null */
    static ProjectTaskDO selectNextTask(List<ProjectTaskDO> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return null;
        }
        return tasks.stream()
                .filter(task -> task.getStatus() != null && task.getStatus() < TASK_STATUS_FINISHED)
                .min(taskOrderComparator())
                .orElse(null);
    }

    /** 按阶段聚合摘要：总数 / 已完成 / 进行中 / 未开始 / 下一项待办 */
    static List<ProjectOverviewRespVO.StageSummary> buildStageSummary(List<ProjectTaskDO> tasks) {
        Map<String, List<ProjectTaskDO>> grouped = new LinkedHashMap<>();
        for (ProjectTaskDO task : tasks) {
            grouped.computeIfAbsent(task.getStageName(), key -> new ArrayList<>()).add(task);
        }
        List<ProjectOverviewRespVO.StageSummary> summary = new ArrayList<>(grouped.size());
        grouped.forEach((stageName, stageTasks) -> {
            ProjectTaskDO first = stageTasks.get(0);
            ProjectOverviewRespVO.StageSummary row = new ProjectOverviewRespVO.StageSummary();
            row.setStageSort(first.getStageSort());
            row.setStageName(stageName);
            row.setTotalCount(stageTasks.size());
            int finished = 0;
            int inProgress = 0;
            int pending = 0;
            for (ProjectTaskDO task : stageTasks) {
                int status = task.getStatus() == null ? 0 : task.getStatus();
                if (status >= TASK_STATUS_FINISHED) {
                    finished++;
                } else if (status == 1) {
                    inProgress++;
                } else {
                    pending++;
                }
            }
            row.setFinishedCount(finished);
            row.setInProgressCount(inProgress);
            row.setPendingCount(pending);
            ProjectTaskDO next = selectNextTask(stageTasks);
            row.setNextTask(next == null ? null : BeanUtils.toBean(next, TaskRespVO.class));
            summary.add(row);
        });
        summary.sort(Comparator.comparingInt(row -> row.getStageSort() == null ? Integer.MAX_VALUE : row.getStageSort()));
        return summary;
    }

    /** 阶段定义（模板解析的中间结构，不对外暴露） */
    private static class StageDef {
        private String name;
        private List<String> actions;
    }
}
