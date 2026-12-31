/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectAcceptanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectAcceptanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTaskMapper;
import cn.iocoder.yudao.module.saas.service.linkage.LinkageService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ProjectDocErrorCode.*;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.PROJECT_DEPT_FORBIDDEN;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.PROJECT_NOT_EXISTS;

/**
 * 项目验收单 Service 实现
 *
 * 三件必须在同一个事务里完成的事：
 *   1) 取号 + 插单（唯一索引撞号要能整体重试）
 *   2) 确认结论（通过 / 需整改 / 不通过）
 *   3) 通过时回写项目状态
 * 少做一步的后果：单据已通过但项目还停在「待开工」，或者两张验收单同时通过同一阶段。
 */
@Service
@Validated
@Slf4j
public class ProjectAcceptanceServiceImpl implements ProjectAcceptanceService {

    private static final String NO_PREFIX = "YS";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    /** 单号撞了重试几次：正常并发下第一次就过，重试只兜「两个事务同时算到同一个序号」 */
    private static final int NO_MAX_ATTEMPTS = 3;
    private static final int REMARK_MAX_LENGTH = 255;
    private static final int REWORK_MAX_LENGTH = 500;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿",
            STATUS_PENDING_CONFIRM, "待确认",
            STATUS_PASSED, "已通过",
            STATUS_REWORK, "需整改",
            STATUS_REJECTED, "不通过",
            STATUS_CANCELLED, "已作废");

    /** 可编辑的状态：只有草稿（签字结论一旦提交就不能再改内容） */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_DRAFT);
    /** 可作废的状态：结论态（3/4/5）不可作废，作废会让「客户签过字的单」凭空消失 */
    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_PENDING_CONFIRM);

    /** 项目状态：与 ProjectErrorCode / PROJECT_STATUS 字典一致 */
    private static final int PROJECT_STATUS_WAIT = 1;
    private static final int PROJECT_STATUS_BUILDING = 2;
    private static final int PROJECT_STATUS_DONE = 3;
    private static final int PROJECT_STATUS_CANCELLED = 4;

    @Resource
    private ProjectAcceptanceMapper acceptanceMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private ProjectTaskMapper projectTaskMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private LinkageService linkageService;

    // ==================== 创建 / 修改 ====================

    /**
     * 创建验收单
     *
     * 单号 = YS + yyyyMMdd + 4 位当日序号，并发处理与盘点单同一套：
     *   uk_biz_acceptance_no(tenant_id, acceptance_no) 是最终保证，
     *   撞号时用 TransactionTemplate 把「取号 + 插单」整个短事务回滚再重试。
     *
     * 刻意不加 @Transactional：重试必须发生在事务**外面**，否则第一次失败会把外层事务
     * 标记成 rollback-only，后面几次重试也一定一起回滚。
     */
    @Override
    public Long createAcceptance(ProjectAcceptanceSaveReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());
        // 同一项目同一阶段只能有一张有效验收单（草稿/待确认/已通过）
        validateStageNotDuplicated(project.getId(), reqVO.getStageName(), null);

        ProjectAcceptanceDO acceptance = new ProjectAcceptanceDO();
        acceptance.setProjectId(project.getId());
        acceptance.setStageName(reqVO.getStageName().trim());
        acceptance.setStageSort(resolveStageSort(project.getId(), reqVO.getStageName(), reqVO.getStageSort()));
        acceptance.setStatus(STATUS_DRAFT);
        acceptance.setSignerName(reqVO.getSignerName());
        acceptance.setSignerPhone(reqVO.getSignerPhone());
        acceptance.setSignImage(reqVO.getSignImage());
        acceptance.setPhotosJson(toJsonArray(reqVO.getPhotos()));
        acceptance.setReworkRemark(clip(reqVO.getReworkRemark(), REWORK_MAX_LENGTH));
        acceptance.setAcceptTime(reqVO.getAcceptTime());
        acceptance.setOperatorId(SecurityFrameworkUtils.getLoginUserId());
        acceptance.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    acceptance.setAcceptanceNo(nextAcceptanceNo());
                    acceptanceMapper.insert(acceptance);
                    return acceptance.getId();
                });
                log.info("[createAcceptance][验收单 {} 创建成功，项目={}，阶段={}]", acceptance.getAcceptanceNo(),
                        project.getId(), acceptance.getStageName());
                return id;
            } catch (DuplicateKeyException e) {
                // 唯一索引冲突有两种来源，必须分开处理：
                //   1) 单号撞了 → 重试取号；
                //   2) 别人同时给同一阶段开了单 → 重试多少次都没用，直接报业务错。
                if (!acceptanceMapper.selectEffectiveList(project.getId(), acceptance.getStageName(), null).isEmpty()) {
                    throw exception(ACCEPTANCE_STAGE_DUPLICATE, acceptance.getStageName());
                }
                if (attempt >= NO_MAX_ATTEMPTS) {
                    log.error("[createAcceptance][验收单号连续 {} 次冲突] acceptanceNo={}", attempt,
                            acceptance.getAcceptanceNo());
                    throw exception(ACCEPTANCE_NO_CONFLICT);
                }
                log.warn("[createAcceptance][验收单号冲突，重试第 {} 次] acceptanceNo={}", attempt,
                        acceptance.getAcceptanceNo());
                acceptance.setId(null);
                acceptance.setAcceptanceNo(null);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAcceptance(ProjectAcceptanceSaveReqVO reqVO) {
        ProjectAcceptanceDO acceptance = validateAcceptanceExists(reqVO.getId());
        ensureStatus(acceptance, EDITABLE_STATUS, "修改验收单");
        validateProject(reqVO.getProjectId());

        String stageName = reqVO.getStageName().trim();
        // 草稿阶段本身不在唯一索引条件里？在（status 1 也算有效），所以改阶段要排除自己再判一次
        validateStageNotDuplicated(reqVO.getProjectId(), stageName, acceptance.getId());

        ProjectAcceptanceDO updateObj = new ProjectAcceptanceDO();
        updateObj.setId(acceptance.getId());
        updateObj.setProjectId(reqVO.getProjectId());
        updateObj.setStageName(stageName);
        updateObj.setStageSort(resolveStageSort(reqVO.getProjectId(), stageName, reqVO.getStageSort()));
        updateObj.setSignerName(reqVO.getSignerName());
        updateObj.setSignerPhone(reqVO.getSignerPhone());
        updateObj.setSignImage(reqVO.getSignImage());
        updateObj.setPhotosJson(toJsonArray(reqVO.getPhotos()));
        updateObj.setReworkRemark(clip(reqVO.getReworkRemark(), REWORK_MAX_LENGTH));
        updateObj.setAcceptTime(reqVO.getAcceptTime());
        updateObj.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        acceptanceMapper.updateById(updateObj);
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<ProjectAcceptanceRespVO> getAcceptancePage(ProjectAcceptancePageReqVO reqVO) {
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        PageResult<ProjectAcceptanceDO> page = acceptanceMapper.selectPage(reqVO, scope.deptIds(), scope.ownerId(), scope.selfOnly());
        PageResult<ProjectAcceptanceRespVO> result = BeanUtils.toBean(page, ProjectAcceptanceRespVO.class);
        fillHead(page.getList(), result.getList());
        return result;
    }

    @Override
    public ProjectAcceptanceRespVO getAcceptance(Long id) {
        ProjectAcceptanceDO acceptance = validateAcceptanceExists(id);
        ProjectAcceptanceRespVO vo = BeanUtils.toBean(acceptance, ProjectAcceptanceRespVO.class);
        fillHead(List.of(acceptance), List.of(vo));
        vo.setPhotos(parseJsonArray(acceptance.getPhotosJson()));
        return vo;
    }

    /** 按项目锚点做部门归属校验：跨门店/空部门项目抛 PROJECT_DEPT_FORBIDDEN（非 500） */
    private void assertProjectVisible(ProjectDO project) {
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(project.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PROJECT_DEPT_FORBIDDEN);
        }
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitAcceptance(Long id) {
        ProjectAcceptanceDO acceptance = validateAcceptanceExists(id);
        ensureStatus(acceptance, EDITABLE_STATUS, "提交确认");

        ProjectAcceptanceDO updateObj = new ProjectAcceptanceDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_PENDING_CONFIRM);
        // 验收时间没填就取提交时间：签字现场多半是「签完顺手拍照提交」，
        // 留空会让「什么时候验的」永远查不出来
        if (acceptance.getAcceptTime() == null) {
            updateObj.setAcceptTime(LocalDateTime.now());
        }
        acceptanceMapper.updateById(updateObj);
    }

    /**
     * 确认结论：唯一会改项目状态的动作
     *
     * 通过时才回写项目状态，需整改/不通过一律不动项目 —— 返工期间项目仍然是「施工中」，
     * 提前改成「已完成」会让人以为这单活已经交付了。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmAcceptance(ProjectAcceptanceConfirmReqVO reqVO) {
        ProjectAcceptanceDO acceptance = validateAcceptanceExists(reqVO.getId());
        ensureStatus(acceptance, Set.of(STATUS_PENDING_CONFIRM), "确认验收结论");

        int targetStatus = switch (reqVO.getConclusion()) {
            case 1 -> STATUS_PASSED;
            case 2 -> STATUS_REWORK;
            default -> STATUS_REJECTED;
        };
        // 整改项是返工的唯一依据：不填等于让施工方猜要改什么
        String reworkRemark = reqVO.getReworkRemark() != null && !reqVO.getReworkRemark().isBlank()
                ? reqVO.getReworkRemark()
                : acceptance.getReworkRemark();
        if (targetStatus != STATUS_PASSED && (reworkRemark == null || reworkRemark.isBlank())) {
            throw exception(ACCEPTANCE_REWORK_REMARK_REQUIRED);
        }

        ProjectAcceptanceDO updateObj = new ProjectAcceptanceDO();
        updateObj.setId(acceptance.getId());
        updateObj.setStatus(targetStatus);
        updateObj.setReworkRemark(clip(reworkRemark, REWORK_MAX_LENGTH));
        updateObj.setConfirmUserId(SecurityFrameworkUtils.getLoginUserId());
        updateObj.setConfirmTime(LocalDateTime.now());
        updateObj.setConfirmRemark(clip(reqVO.getConfirmRemark(), REMARK_MAX_LENGTH));
        acceptanceMapper.updateById(updateObj);

        if (targetStatus == STATUS_PASSED) {
            writeBackProjectStatus(acceptance.getProjectId(), acceptance.getStageName());
            // 板块联动：验收通过 → 自动回访工单（默认关闭，开关在「系统管理 → 板块管理」；
            // 内部已吞掉所有异常，并走独立事务，不会影响本次确认验收的结果）
            linkageService.onAcceptancePassed(acceptance, projectMapper.selectById(acceptance.getProjectId()));
        }
        log.info("[confirmAcceptance][验收单 {} 结论={}，阶段={}]", acceptance.getAcceptanceNo(), targetStatus,
                acceptance.getStageName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAcceptance(Long id, String reason) {
        ProjectAcceptanceDO acceptance = validateAcceptanceExists(id);
        ensureStatus(acceptance, CANCELLABLE_STATUS, "作废");

        ProjectAcceptanceDO updateObj = new ProjectAcceptanceDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_CANCELLED);
        updateObj.setConfirmRemark(clip(reason, REMARK_MAX_LENGTH));
        acceptanceMapper.updateById(updateObj);
    }

    // ==================== 项目状态回写 ====================

    /**
     * 验收通过后回写 prj_project.status
     *
     * 映射规则完全照搬 ProjectServiceImpl 已有的口径，不新造阶段模型：
     *   - prj_project.status 只有 4 个值（1 待开工 / 2 施工中 / 3 已完成 / 4 已作废），
     *     没有「阶段」这一列 —— 阶段只存在于 prj_task.stage_name（8 阶段 × 5 操作）。
     *   - 所以「回写到下一阶段」在本数据模型里只能落成两档：
     *       验收的是最后一个阶段（stage_sort 最大，默认流程里是「验收交付」）→ 3 已完成；
     *       其余阶段 → 2 施工中（与 ProjectServiceImpl.markProjectStarted 把 1 推进到 2 同一条规则）。
     *   - 已作废的项目不复活：作废是人工决策，不该被一张验收单改回来。
     *
     * 为什么「是不是最后一个阶段」用 prj_task 现算而不是写死「验收交付」四个字：
     *   阶段名来自施工模板，租户可以自定义（水电 / 木工 / 油漆 / 竣工…），
     *   写死中文只会在换成自定义模板后静默失效。
     */
    private void writeBackProjectStatus(Long projectId, String stageName) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            return;
        }
        if (Objects.equals(project.getStatus(), PROJECT_STATUS_CANCELLED)) {
            log.info("[writeBackProjectStatus][项目({}) 已作废，不回写状态]", projectId);
            return;
        }
        int target = isFinalStage(projectId, stageName) ? PROJECT_STATUS_DONE : PROJECT_STATUS_BUILDING;
        if (Objects.equals(project.getStatus(), target)) {
            return;
        }
        ProjectDO updateObj = new ProjectDO();
        updateObj.setId(projectId);
        updateObj.setStatus(target);
        projectMapper.updateById(updateObj);
        log.info("[writeBackProjectStatus][项目({}) 状态 {} → {}（验收阶段 {}）]", projectId, project.getStatus(),
                target, stageName);
    }

    /** 该阶段是否项目施工矩阵里的最后一个阶段（stage_sort 最大） */
    private boolean isFinalStage(Long projectId, String stageName) {
        List<ProjectTaskDO> tasks = projectTaskMapper.selectListByProjectId(projectId);
        String finalStage = null;
        int maxSort = Integer.MIN_VALUE;
        for (ProjectTaskDO task : tasks) {
            int sort = task.getStageSort() == null ? 0 : task.getStageSort();
            if (sort > maxSort) {
                maxSort = sort;
                finalStage = task.getStageName();
            }
        }
        if (finalStage == null) {
            // 矩阵没生成（项目刚建、任务生成失败）：按「非最终阶段」处理，
            // 宁可停在施工中，也不能把项目误判成已完成
            log.warn("[isFinalStage][项目({}) 没有施工任务，无法判断最终阶段]", projectId);
            return false;
        }
        return finalStage.equals(stageName);
    }

    // ==================== 私有方法 ====================

    private ProjectAcceptanceDO validateAcceptanceExists(Long id) {
        ProjectAcceptanceDO acceptance = id == null ? null : acceptanceMapper.selectById(id);
        if (acceptance == null) {
            throw exception(ACCEPTANCE_NOT_EXISTS);
        }
        assertProjectVisible(projectMapper.selectById(acceptance.getProjectId()));
        return acceptance;
    }

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        assertProjectVisible(project);
        if (Objects.equals(project.getStatus(), PROJECT_STATUS_CANCELLED)) {
            throw exception(ACCEPTANCE_PROJECT_CANCELLED);
        }
        return project;
    }

    private void validateStageNotDuplicated(Long projectId, String stageName, Long excludeId) {
        if (stageName == null || stageName.isBlank()) {
            throw exception(ACCEPTANCE_STAGE_REQUIRED);
        }
        List<ProjectAcceptanceDO> exists = acceptanceMapper.selectEffectiveList(projectId, stageName.trim(), excludeId);
        if (!exists.isEmpty()) {
            throw exception(ACCEPTANCE_STAGE_DUPLICATE, stageName.trim());
        }
    }

    /**
     * 阶段顺序：前端没传就从施工矩阵里按阶段名反查
     *
     * 不传 stageSort 时列表会按 0 排，看起来像「阶段顺序错了」，
     * 而真相只是前端没带 —— 从矩阵反查一次就能避免这种假故障。
     */
    private Integer resolveStageSort(Long projectId, String stageName, Integer stageSort) {
        if (stageSort != null) {
            return stageSort;
        }
        for (ProjectTaskDO task : projectTaskMapper.selectListByProjectId(projectId)) {
            if (Objects.equals(task.getStageName(), stageName == null ? null : stageName.trim())) {
                return task.getStageSort() == null ? 0 : task.getStageSort();
            }
        }
        return 0;
    }

    private void ensureStatus(ProjectAcceptanceDO acceptance, Set<Integer> allowed, String action) {
        Integer status = acceptance.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(ACCEPTANCE_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    /** 列表头字段：项目名、制单人、确认人一次查完（不在循环里逐条查） */
    private void fillHead(List<ProjectAcceptanceDO> list, List<ProjectAcceptanceRespVO> vos) {
        if (list.isEmpty() || vos.isEmpty()) {
            return;
        }
        List<Long> projectIds = list.stream().map(ProjectAcceptanceDO::getProjectId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, ProjectDO> projects = projectIds.isEmpty() ? Collections.emptyMap()
                : projectMapper.selectByIds(projectIds).stream()
                        .collect(Collectors.toMap(ProjectDO::getId, Function.identity(), (a, b) -> a));
        Set<Long> userIds = list.stream()
                .flatMap(row -> Stream.of(row.getOperatorId(), row.getConfirmUserId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);

        for (int i = 0; i < list.size(); i++) {
            ProjectAcceptanceDO acceptance = list.get(i);
            ProjectAcceptanceRespVO vo = vos.get(i);
            ProjectDO project = projects.get(acceptance.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
                vo.setProjectStatus(project.getStatus());
            }
            vo.setStatusLabel(statusLabel(acceptance.getStatus()));
            AdminUserRespDTO operator = acceptance.getOperatorId() == null ? null
                    : users.get(acceptance.getOperatorId());
            if (operator != null) {
                vo.setOperatorName(operator.getNickname());
            }
            AdminUserRespDTO confirmer = acceptance.getConfirmUserId() == null ? null
                    : users.get(acceptance.getConfirmUserId());
            if (confirmer != null) {
                vo.setConfirmUserName(confirmer.getNickname());
            }
        }
    }

    private static String toJsonArray(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            // 空数组也要落 "[]"，不能留 null：jsonb 列 NOT NULL，且前端拿 null 会渲染成「加载失败」
            return "[]";
        }
        List<String> cleaned = new ArrayList<>(urls.size());
        for (String url : urls) {
            if (url != null && !url.isBlank()) {
                cleaned.add(url.trim());
            }
        }
        return JsonUtils.toJsonString(cleaned);
    }

    private static List<String> parseJsonArray(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = JsonUtils.parseArray(json, String.class);
            return list == null ? List.of() : list;
        } catch (Exception e) {
            log.warn("[parseJsonArray][照片 JSON 解析失败]{}", json, e);
            return List.of();
        }
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    /**
     * 验收单号：YS + yyyyMMdd + 4 位当日序号
     *
     * 必须在本事务内调用（带 FOR UPDATE），且外层要能接住唯一索引冲突后重试，
     * 否则两个并发创建会拿到同一个号。
     */
    private String nextAcceptanceNo() {
        String prefix = NO_PREFIX + LocalDate.now().format(DATE_FMT);
        ProjectAcceptanceDO last = acceptanceMapper.selectLastByNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getAcceptanceNo() != null
                && last.getAcceptanceNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getAcceptanceNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextAcceptanceNo][单号后缀非数字，重置序号] acceptanceNo={}", last.getAcceptanceNo());
            }
        }
        if (seq > 9999) {
            // 4 位序号用完了。与其生成 5 位破坏格式，不如让人知道当天的量已经超出设计
            log.error("[nextAcceptanceNo][当日验收单号已用尽] prefix={}", prefix);
            throw exception(ACCEPTANCE_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

}
