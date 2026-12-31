/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionIssueRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionSubmitReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.InspectionIssueDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectInspectionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.InspectionIssueMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectInspectionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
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

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ProjectDocErrorCode.*;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.PROJECT_DEPT_FORBIDDEN;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.PROJECT_NOT_EXISTS;

/**
 * 项目巡检单 Service 实现
 *
 * 与验收单同一套骨架（取号重试、状态机强校验），多出来的一件事是
 * 「巡检项不合格 → 自动生成整改项 → 整改完 → 巡检单转整改完成」这条链：
 * 三个状态必须由同一处推进，任何一步交给前端传状态，都会出现
 * 「单据说有整改项、整改表里空空」或者「整改项都完了、单据还挂着有整改项」。
 */
@Service
@Validated
@Slf4j
public class ProjectInspectionServiceImpl implements ProjectInspectionService {

    private static final String NO_PREFIX = "XJ";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int NO_MAX_ATTEMPTS = 3;
    private static final int REMARK_MAX_LENGTH = 255;
    private static final int CONCLUSION_MAX_LENGTH = 255;
    private static final int DESCRIPTION_MAX_LENGTH = 500;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_PENDING, "待巡检",
            STATUS_INSPECTED, "已巡检",
            STATUS_HAS_ISSUE, "有整改项",
            STATUS_REWORK_DONE, "整改完成",
            STATUS_CANCELLED, "已作废");

    private static final Map<Integer, String> TYPE_LABELS = Map.of(
            TYPE_PERIODIC, "定期巡检",
            TYPE_SPECIAL, "专项巡检",
            TYPE_RECHECK, "整改复检");

    private static final Map<Integer, String> ISSUE_STATUS_LABELS = Map.of(
            ISSUE_PENDING, "待整改",
            ISSUE_FIXED, "已整改",
            ISSUE_RECHECKED, "已复检");

    /** 可编辑的状态：只有「待巡检」（提交后巡检项就是现场证据，不能再改） */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_PENDING);
    /** 可作废的状态：已有整改项的不能作废 —— 作废后整改项就成了无人认领的孤儿 */
    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_PENDING, STATUS_INSPECTED);

    private static final int PROJECT_STATUS_CANCELLED = 4;

    @Resource
    private ProjectInspectionMapper inspectionMapper;
    @Resource
    private InspectionIssueMapper issueMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 创建 / 修改 ====================

    @Override
    public Long createInspection(ProjectInspectionSaveReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());

        ProjectInspectionDO inspection = new ProjectInspectionDO();
        inspection.setProjectId(project.getId());
        inspection.setType(reqVO.getType());
        inspection.setStatus(STATUS_PENDING);
        inspection.setItemsJson("[]");
        inspection.setIssueCount(0);
        inspection.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    inspection.setInspectionNo(nextInspectionNo());
                    inspectionMapper.insert(inspection);
                    return inspection.getId();
                });
                log.info("[createInspection][巡检单 {} 创建成功，项目={}]", inspection.getInspectionNo(), project.getId());
                return id;
            } catch (DuplicateKeyException e) {
                if (attempt >= NO_MAX_ATTEMPTS) {
                    log.error("[createInspection][巡检单号连续 {} 次冲突] inspectionNo={}", attempt,
                            inspection.getInspectionNo());
                    throw exception(INSPECTION_NO_CONFLICT);
                }
                log.warn("[createInspection][巡检单号冲突，重试第 {} 次] inspectionNo={}", attempt,
                        inspection.getInspectionNo());
                inspection.setId(null);
                inspection.setInspectionNo(null);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateInspection(ProjectInspectionSaveReqVO reqVO) {
        ProjectInspectionDO inspection = validateInspectionExists(reqVO.getId());
        ensureStatus(inspection, EDITABLE_STATUS, "修改巡检单");
        validateProject(reqVO.getProjectId());

        ProjectInspectionDO updateObj = new ProjectInspectionDO();
        updateObj.setId(inspection.getId());
        updateObj.setProjectId(reqVO.getProjectId());
        updateObj.setType(reqVO.getType());
        updateObj.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        inspectionMapper.updateById(updateObj);
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<ProjectInspectionRespVO> getInspectionPage(ProjectInspectionPageReqVO reqVO) {
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        PageResult<ProjectInspectionDO> page = inspectionMapper.selectPage(reqVO, scope.deptIds(), scope.ownerId(), scope.selfOnly());
        PageResult<ProjectInspectionRespVO> result = BeanUtils.toBean(page, ProjectInspectionRespVO.class);
        fillHead(page.getList(), result.getList());
        // 列表不返回 items / issues：jsonb 里可能带十几张照片，一页 20 条直接撑爆响应
        result.getList().forEach(vo -> vo.setItems(null));
        return result;
    }

    @Override
    public ProjectInspectionRespVO getInspection(Long id) {
        ProjectInspectionDO inspection = validateInspectionExists(id);
        ProjectInspectionRespVO vo = BeanUtils.toBean(inspection, ProjectInspectionRespVO.class);
        fillHead(List.of(inspection), List.of(vo));
        vo.setItems(parseItems(inspection.getItemsJson()));
        vo.setIssues(BeanUtils.toBean(issueMapper.selectListByInspectionId(id), ProjectInspectionIssueRespVO.class));
        vo.getIssues().forEach(issue -> issue.setStatusLabel(issueStatusLabel(issue.getStatus())));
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

    // ==================== 提交巡检结果 ====================

    /**
     * 提交巡检结果：一次写三样东西
     *   1) 巡检项 jsonb（现场证据）
     *   2) 单据状态（全合格 2 / 有不合格 3）
     *   3) 每个不合格项对应的整改项
     * 全在一个事务里：任何一步失败都整体回滚，不会出现「单据说有 2 条整改项、整改表里只有 1 条」。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitInspection(ProjectInspectionSubmitReqVO reqVO) {
        ProjectInspectionDO inspection = validateInspectionExists(reqVO.getId());
        ensureStatus(inspection, EDITABLE_STATUS, "提交巡检结果");

        List<ProjectInspectionItemVO> items = reqVO.getItems();
        if (items == null || items.isEmpty()) {
            throw exception(INSPECTION_ITEMS_REQUIRED);
        }
        List<ProjectInspectionItemVO> qualifiedItems = new ArrayList<>(items.size());
        List<ProjectInspectionItemVO> failedItems = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ProjectInspectionItemVO item = items.get(i);
            if (item == null || item.getName() == null || item.getName().isBlank() || item.getQualified() == null) {
                throw exception(INSPECTION_ITEM_INVALID, i + 1);
            }
            ProjectInspectionItemVO cleaned = new ProjectInspectionItemVO();
            cleaned.setName(item.getName().trim());
            cleaned.setQualified(item.getQualified());
            cleaned.setRemark(clip(item.getRemark(), DESCRIPTION_MAX_LENGTH));
            cleaned.setPhotos(item.getPhotos() == null ? List.of() : item.getPhotos());
            cleaned.setDueDate(item.getDueDate());
            qualifiedItems.add(cleaned);
            if (!Boolean.TRUE.equals(item.getQualified())) {
                failedItems.add(cleaned);
            }
        }

        LocalDateTime inspectTime = reqVO.getInspectTime() == null ? LocalDateTime.now() : reqVO.getInspectTime();
        String inspectorName = resolveInspectorName(reqVO);

        int targetStatus = failedItems.isEmpty() ? STATUS_INSPECTED : STATUS_HAS_ISSUE;
        ProjectInspectionDO updateObj = new ProjectInspectionDO();
        updateObj.setId(inspection.getId());
        updateObj.setStatus(targetStatus);
        updateObj.setItemsJson(JsonUtils.toJsonString(qualifiedItems));
        updateObj.setInspectorId(reqVO.getInspectorId());
        updateObj.setInspectorName(inspectorName);
        updateObj.setInspectTime(inspectTime);
        updateObj.setConclusion(clip(reqVO.getConclusion(), CONCLUSION_MAX_LENGTH));
        updateObj.setIssueCount(failedItems.size());
        inspectionMapper.updateById(updateObj);

        // 不合格项 → 整改项。描述 = 项名 + 现场备注，巡检时写的原话就是整改要求
        for (ProjectInspectionItemVO item : failedItems) {
            InspectionIssueDO issue = new InspectionIssueDO();
            issue.setInspectionId(inspection.getId());
            issue.setProjectId(inspection.getProjectId());
            issue.setDescription(clip(buildIssueDescription(item), DESCRIPTION_MAX_LENGTH));
            issue.setDueDate(item.getDueDate());
            issue.setStatus(ISSUE_PENDING);
            issueMapper.insert(issue);
        }

        log.info("[submitInspection][巡检单 {} 提交，巡检项 {} 个，不合格 {} 个 → 状态 {}]", inspection.getInspectionNo(),
                qualifiedItems.size(), failedItems.size(), targetStatus);
    }

    /**
     * 整改项推进
     *
     * 只许往前推（1 → 2 → 3），不许回退：已经复检过的整改项退回「待整改」，
     * 会让复检单上的签字变成假的。
     * 该单下全部整改项都 >= 2 已整改 时，巡检单自动转 4 整改完成。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateIssueStatus(Long issueId, Integer status, String recheckNo, String remark) {
        InspectionIssueDO issue = issueId == null ? null : issueMapper.selectById(issueId);
        if (issue == null) {
            throw exception(INSPECTION_ISSUE_NOT_EXISTS);
        }
        if (status == null || (status != ISSUE_FIXED && status != ISSUE_RECHECKED)) {
            throw exception(INSPECTION_ISSUE_STATUS_INVALID);
        }
        int current = issue.getStatus() == null ? ISSUE_PENDING : issue.getStatus();
        if (current >= status) {
            log.info("[updateIssueStatus][整改项 {} 当前已是 {}，忽略推进到 {}]", issueId, current, status);
            return;
        }

        InspectionIssueDO updateObj = new InspectionIssueDO();
        updateObj.setId(issueId);
        updateObj.setStatus(status);
        if (recheckNo != null && !recheckNo.isBlank()) {
            updateObj.setRecheckNo(clip(recheckNo.trim(), 32));
        }
        if (status == ISSUE_RECHECKED) {
            updateObj.setRecheckTime(LocalDateTime.now());
        }
        if (remark != null) {
            updateObj.setRemark(clip(remark, REMARK_MAX_LENGTH));
        }
        issueMapper.updateById(updateObj);

        markInspectionReworkDone(issue.getInspectionId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelInspection(Long id, String reason) {
        ProjectInspectionDO inspection = validateInspectionExists(id);
        ensureStatus(inspection, CANCELLABLE_STATUS, "作废");

        ProjectInspectionDO updateObj = new ProjectInspectionDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_CANCELLED);
        updateObj.setRemark(clip(reason, REMARK_MAX_LENGTH));
        inspectionMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    /** 全部整改项都处理完（>= 2 已整改）才把巡检单推到 4 整改完成 */
    private void markInspectionReworkDone(Long inspectionId) {
        if (inspectionId == null) {
            return;
        }
        List<InspectionIssueDO> issues = issueMapper.selectListByInspectionId(inspectionId);
        if (issues.isEmpty()) {
            return;
        }
        boolean allDone = issues.stream()
                .allMatch(issue -> issue.getStatus() != null && issue.getStatus() >= ISSUE_FIXED);
        if (!allDone) {
            return;
        }
        ProjectInspectionDO inspection = inspectionMapper.selectById(inspectionId);
        // 只有「有整改项」才需要转「整改完成」；已作废的不动
        if (inspection == null || !Objects.equals(inspection.getStatus(), STATUS_HAS_ISSUE)) {
            return;
        }
        ProjectInspectionDO updateObj = new ProjectInspectionDO();
        updateObj.setId(inspectionId);
        updateObj.setStatus(STATUS_REWORK_DONE);
        inspectionMapper.updateById(updateObj);
        log.info("[markInspectionReworkDone][巡检单 {} 全部整改项已处理，转整改完成]", inspection.getInspectionNo());
    }

    /** 巡检人：外部监理只填姓名，内部员工从账号补姓名 */
    private String resolveInspectorName(ProjectInspectionSubmitReqVO reqVO) {
        if (reqVO.getInspectorName() != null && !reqVO.getInspectorName().isBlank()) {
            return reqVO.getInspectorName().trim();
        }
        if (reqVO.getInspectorId() != null) {
            AdminUserRespDTO user = adminUserApi.getUser(reqVO.getInspectorId());
            if (user != null) {
                return user.getNickname();
            }
        }
        // 兜底记当前登录人：巡检单没有巡检人，等于这张单没人负责
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        AdminUserRespDTO loginUser = loginUserId == null ? null : adminUserApi.getUser(loginUserId);
        return loginUser == null ? null : loginUser.getNickname();
    }

    private static String buildIssueDescription(ProjectInspectionItemVO item) {
        if (item.getRemark() == null || item.getRemark().isBlank()) {
            return item.getName();
        }
        return item.getName() + "：" + item.getRemark();
    }

    private ProjectInspectionDO validateInspectionExists(Long id) {
        ProjectInspectionDO inspection = id == null ? null : inspectionMapper.selectById(id);
        if (inspection == null) {
            throw exception(INSPECTION_NOT_EXISTS);
        }
        assertProjectVisible(projectMapper.selectById(inspection.getProjectId()));
        return inspection;
    }

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        assertProjectVisible(project);
        if (Objects.equals(project.getStatus(), PROJECT_STATUS_CANCELLED)) {
            throw exception(INSPECTION_PROJECT_CANCELLED);
        }
        return project;
    }

    private void ensureStatus(ProjectInspectionDO inspection, Set<Integer> allowed, String action) {
        Integer status = inspection.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(INSPECTION_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private static String issueStatusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return ISSUE_STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private void fillHead(List<ProjectInspectionDO> list, List<ProjectInspectionRespVO> vos) {
        if (list.isEmpty() || vos.isEmpty()) {
            return;
        }
        List<Long> projectIds = list.stream().map(ProjectInspectionDO::getProjectId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, ProjectDO> projects = projectIds.isEmpty() ? Collections.emptyMap()
                : projectMapper.selectByIds(projectIds).stream()
                        .collect(Collectors.toMap(ProjectDO::getId, Function.identity(), (a, b) -> a));

        for (int i = 0; i < list.size(); i++) {
            ProjectInspectionDO inspection = list.get(i);
            ProjectInspectionRespVO vo = vos.get(i);
            ProjectDO project = projects.get(inspection.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            vo.setStatusLabel(statusLabel(inspection.getStatus()));
            vo.setTypeLabel(inspection.getType() == null ? null
                    : TYPE_LABELS.getOrDefault(inspection.getType(), "未知"));
        }
    }

    private static List<ProjectInspectionItemVO> parseItems(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<ProjectInspectionItemVO> items = JsonUtils.parseArray(json, ProjectInspectionItemVO.class);
            return items == null ? List.of() : items;
        } catch (Exception e) {
            log.warn("[parseItems][巡检项 JSON 解析失败]{}", json, e);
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
     * 巡检单号：XJ + yyyyMMdd + 4 位当日序号
     *
     * 必须在本事务内调用（带 FOR UPDATE），外层要能接住唯一索引冲突后重试。
     */
    private String nextInspectionNo() {
        String prefix = NO_PREFIX + LocalDate.now().format(DATE_FMT);
        ProjectInspectionDO last = inspectionMapper.selectLastByNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getInspectionNo() != null
                && last.getInspectionNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getInspectionNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextInspectionNo][单号后缀非数字，重置序号] inspectionNo={}", last.getInspectionNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextInspectionNo][当日巡检单号已用尽] prefix={}", prefix);
            throw exception(INSPECTION_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

}
