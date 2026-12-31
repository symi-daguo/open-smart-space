/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchAssignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDispatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectDispatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectTaskMapper;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
 * 项目派工单 Service 实现
 *
 * 与验收单/巡检单同一套骨架（取号重试、状态机强校验、列表头字段一次查完），
 * 差异在于它的每一条校验都对应一次真实的责任划分：
 *   同一阶段只能有一张未作废单（不能两个人干同一段活）、
 *   已结算不能改工费（不能改已付款的凭证）。
 */
@Service
@Validated
@Slf4j
public class ProjectDispatchServiceImpl implements ProjectDispatchService {

    private static final String NO_PREFIX = "PG";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int NO_MAX_ATTEMPTS = 3;
    private static final int REMARK_MAX_LENGTH = 255;
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_PENDING, "待派单",
            STATUS_ASSIGNED, "已派单",
            STATUS_WORKING, "施工中",
            STATUS_FINISHED, "已完工",
            STATUS_SETTLED, "已结算",
            STATUS_CANCELLED, "已作废");

    private static final Map<Integer, String> WORKER_TYPE_LABELS = Map.of(
            WORKER_TYPE_INTERNAL, "内部员工",
            WORKER_TYPE_EXTERNAL, "外部师傅");

    /** 可改计划日期/工费的状态：已结算与已作废都不行 */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_PENDING, STATUS_ASSIGNED,
            STATUS_WORKING, STATUS_FINISHED);
    /** 可作废的状态：已完工(4)/已结算(5) 不可作废 —— 干了活却把单作废，工费就无从追溯 */
    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_PENDING, STATUS_ASSIGNED, STATUS_WORKING);

    private static final int PROJECT_STATUS_CANCELLED = 4;

    @Resource
    // 字段名不能叫 dispatchMapper：@Resource 先按名字匹配，
    // 会命中 iot.DispatchMapper 的 bean（同为 dispatchMapper），类型不符直接启动失败。
    private ProjectDispatchMapper projectDispatchMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private ProjectTaskMapper projectTaskMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 创建 / 修改 ====================

    /**
     * 创建派工单
     *
     * 单号 = PG + yyyyMMdd + 4 位当日序号。撞号重试与盘点单同一套：
     * 唯一索引是最终保证，TransactionTemplate 把「取号 + 插单」包成短事务整体重试。
     */
    @Override
    public Long createDispatch(ProjectDispatchSaveReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());
        validateSlotFree(project.getId(), reqVO.getStageName(), null);

        ProjectDispatchDO dispatch = new ProjectDispatchDO();
        dispatch.setProjectId(project.getId());
        dispatch.setStageName(reqVO.getStageName().trim());
        dispatch.setStageSort(resolveStageSort(project.getId(), reqVO.getStageName(), reqVO.getStageSort()));
        dispatch.setStatus(STATUS_PENDING);
        dispatch.setWorkerType(WORKER_TYPE_INTERNAL);
        dispatch.setLaborFee(ZERO);
        dispatch.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        applyThirdPartyFields(reqVO, dispatch);

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    dispatch.setDispatchNo(nextDispatchNo());
                    projectDispatchMapper.insert(dispatch);
                    return dispatch.getId();
                });
                log.info("[createDispatch][派工单 {} 创建成功，项目={}，阶段={}]", dispatch.getDispatchNo(),
                        project.getId(), dispatch.getStageName());
                return id;
            } catch (DuplicateKeyException e) {
                // 冲突有两种来源：单号撞了可重试；阶段已被占用重试多少次都没用
                List<ProjectDispatchDO> occupied = projectDispatchMapper.selectActiveList(project.getId(),
                        dispatch.getStageName(), null);
                if (!occupied.isEmpty()) {
                    throw exception(DISPATCH_STAGE_OCCUPIED, dispatch.getStageName(),
                            occupied.get(0).getDispatchNo());
                }
                if (attempt >= NO_MAX_ATTEMPTS) {
                    log.error("[createDispatch][派工单号连续 {} 次冲突] dispatchNo={}", attempt, dispatch.getDispatchNo());
                    throw exception(DISPATCH_NO_CONFLICT);
                }
                log.warn("[createDispatch][派工单号冲突，重试第 {} 次] dispatchNo={}", attempt, dispatch.getDispatchNo());
                dispatch.setId(null);
                dispatch.setDispatchNo(null);
            }
        }
    }

    /**
     * 修改派工单
     *
     * 工费冻结规则：status = 5 已结算 之后，laborFee 一律不可改。
     * 判「有没有改」而不是「传没传」：前端每次都会把整行带回来，
     * 只要值相同就应当放行，否则结算后连备注都改不了。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDispatch(ProjectDispatchSaveReqVO reqVO) {
        ProjectDispatchDO dispatch = validateDispatchExists(reqVO.getId());
        ensureStatus(dispatch, EDITABLE_STATUS, "修改派工单");
        validateProject(reqVO.getProjectId());

        String stageName = reqVO.getStageName().trim();
        validateSlotFree(reqVO.getProjectId(), stageName, dispatch.getId());

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(dispatch.getId());
        updateObj.setProjectId(reqVO.getProjectId());
        updateObj.setStageName(stageName);
        updateObj.setStageSort(resolveStageSort(reqVO.getProjectId(), stageName, reqVO.getStageSort()));
        updateObj.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        applyThirdPartyFields(reqVO, updateObj);
        projectDispatchMapper.updateById(updateObj);
    }

    /**
     * 第三方下单信息：创建和更新都要写，抽出来避免两处复制同一批字段。
     *
     * <p>长度上限对齐数据库列宽（province/city/county 32、地址 500、姓名 64、手机 32）。
     * 用 clip 截断而不是直接 set：超长会直接抛 SQL 异常，截断至少还能存下来并让人看到是哪里长了。
     */
    private void applyThirdPartyFields(ProjectDispatchSaveReqVO reqVO, ProjectDispatchDO target) {
        target.setServiceProvince(clip(reqVO.getServiceProvince(), 32));
        target.setServiceCity(clip(reqVO.getServiceCity(), 32));
        target.setServiceCounty(clip(reqVO.getServiceCounty(), 32));
        target.setServiceAddress(clip(reqVO.getServiceAddress(), 500));
        target.setBuyerName(clip(reqVO.getBuyerName(), 64));
        target.setBuyerPhone(clip(reqVO.getBuyerPhone(), 32));
        target.setThirdServeCategory(reqVO.getThirdServeCategory());
        target.setThirdServeType(reqVO.getThirdServeType());
    }

    /**
     * 调整工费
     *
     * 已结算后工费冻结：结算就是「这笔钱定了」，改金额等于改已付款凭证。
     * 其余未作废状态允许改（返工加价、材料涨价），每次改动都会留 updater。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeLaborFee(Long id, BigDecimal laborFee) {
        ProjectDispatchDO dispatch = validateDispatchExists(id);
        // 先判已结算，再判通用可编辑状态：这样结算后改工费报的是「已结算不可改金额」，
        // 而不是含糊的「当前状态不能调整工费」
        if (Objects.equals(dispatch.getStatus(), STATUS_SETTLED)) {
            throw exception(DISPATCH_FEE_IMMUTABLE);
        }
        ensureStatus(dispatch, EDITABLE_STATUS, "调整工费");
        if (laborFee == null || laborFee.signum() < 0) {
            throw exception(DISPATCH_FEE_INVALID);
        }

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(id);
        updateObj.setLaborFee(laborFee.setScale(2, java.math.RoundingMode.HALF_UP));
        projectDispatchMapper.updateById(updateObj);

        log.info("[changeLaborFee][派工单 {} 工费 {} → {}]", dispatch.getDispatchNo(), dispatch.getLaborFee(), laborFee);
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<ProjectDispatchRespVO> getDispatchPage(ProjectDispatchPageReqVO reqVO) {
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        PageResult<ProjectDispatchDO> page = projectDispatchMapper.selectPage(reqVO, scope.deptIds(), scope.ownerId(), scope.selfOnly());
        PageResult<ProjectDispatchRespVO> result = BeanUtils.toBean(page, ProjectDispatchRespVO.class);
        fillHead(page.getList(), result.getList());
        return result;
    }

    @Override
    public ProjectDispatchRespVO getDispatch(Long id) {
        ProjectDispatchDO dispatch = validateDispatchExists(id);
        ProjectDispatchRespVO vo = BeanUtils.toBean(dispatch, ProjectDispatchRespVO.class);
        fillHead(List.of(dispatch), List.of(vo));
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
    public void assignDispatch(ProjectDispatchAssignReqVO reqVO) {
        ProjectDispatchDO dispatch = validateDispatchExists(reqVO.getId());
        ensureStatus(dispatch, Set.of(STATUS_PENDING), "派单");

        String workerName = trimToNull(reqVO.getWorkerName());
        String workerPhone = trimToNull(reqVO.getWorkerPhone());
        Long workerUserId = reqVO.getWorkerUserId();
        Long workerDeptId = reqVO.getWorkerDeptId();

        if (Objects.equals(reqVO.getWorkerType(), WORKER_TYPE_INTERNAL)) {
            AdminUserRespDTO user = workerUserId == null ? null : adminUserApi.getUser(workerUserId);
            if (user == null) {
                throw exception(DISPATCH_WORKER_REQUIRED);
            }
            // 姓名/部门从账号取，不信前端传的：人员改了名，历史单要显示当时的名字（本次快照）
            workerName = user.getNickname();
            workerDeptId = user.getDeptId();
            workerPhone = workerPhone != null ? workerPhone : user.getMobile();
        } else if (workerName == null || workerPhone == null) {
            // 外部师傅没有账号，姓名和电话是可追责的唯一线索，缺一个都不行
            throw exception(DISPATCH_WORKER_REQUIRED);
        }

        if (reqVO.getPlanStartDate() != null && reqVO.getPlanEndDate() != null
                && reqVO.getPlanEndDate().isBefore(reqVO.getPlanStartDate())) {
            throw exception(DISPATCH_PLAN_DATE_INVALID);
        }

        BigDecimal fee = reqVO.getLaborFee() == null ? ZERO : reqVO.getLaborFee();
        if (fee.signum() < 0) {
            throw exception(DISPATCH_FEE_INVALID);
        }

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(dispatch.getId());
        updateObj.setStatus(STATUS_ASSIGNED);
        updateObj.setWorkerType(reqVO.getWorkerType());
        updateObj.setWorkerUserId(workerUserId);
        updateObj.setWorkerDeptId(workerDeptId);
        updateObj.setWorkerName(workerName);
        updateObj.setWorkerPhone(workerPhone);
        updateObj.setPlanStartDate(reqVO.getPlanStartDate());
        updateObj.setPlanEndDate(reqVO.getPlanEndDate());
        updateObj.setLaborFee(fee.setScale(2, java.math.RoundingMode.HALF_UP));
        updateObj.setAssignerId(SecurityFrameworkUtils.getLoginUserId());
        updateObj.setAssignTime(LocalDateTime.now());
        updateObj.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        projectDispatchMapper.updateById(updateObj);

        log.info("[assignDispatch][派工单 {} 已派给 {}（{}），工费 {}]", dispatch.getDispatchNo(), workerName,
                reqVO.getWorkerType(), fee);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startDispatch(Long id) {
        ProjectDispatchDO dispatch = validateDispatchExists(id);
        ensureStatus(dispatch, Set.of(STATUS_ASSIGNED), "开工");

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_WORKING);
        // 实际日期只补不清：返工重开时保留第一次的真实开工日
        if (dispatch.getActualStartDate() == null) {
            updateObj.setActualStartDate(LocalDate.now());
        }
        projectDispatchMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishDispatch(Long id) {
        ProjectDispatchDO dispatch = validateDispatchExists(id);
        ensureStatus(dispatch, Set.of(STATUS_WORKING), "报完工");

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_FINISHED);
        if (dispatch.getActualEndDate() == null) {
            updateObj.setActualEndDate(LocalDate.now());
        }
        updateObj.setFinishTime(LocalDateTime.now());
        projectDispatchMapper.updateById(updateObj);
    }

    /**
     * 结算：4 已完工 → 5 已结算
     *
     * 只允许从「已完工」结算：没完工就结算，等于给没干的活付钱。
     * 结算后 laborFee 冻结（update 里拦截），所以这里不再接受金额入参，只记结算时间。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleDispatch(Long id, String remark) {
        ProjectDispatchDO dispatch = validateDispatchExists(id);
        ensureStatus(dispatch, Set.of(STATUS_FINISHED), "结算");

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_SETTLED);
        updateObj.setSettleTime(LocalDateTime.now());
        if (remark != null && !remark.isBlank()) {
            updateObj.setRemark(clip(remark, REMARK_MAX_LENGTH));
        }
        projectDispatchMapper.updateById(updateObj);

        log.info("[settleDispatch][派工单 {} 已结算，工费 {}]", dispatch.getDispatchNo(), dispatch.getLaborFee());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelDispatch(Long id, String reason) {
        ProjectDispatchDO dispatch = validateDispatchExists(id);
        ensureStatus(dispatch, CANCELLABLE_STATUS, "作废");

        ProjectDispatchDO updateObj = new ProjectDispatchDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_CANCELLED);
        updateObj.setCancelReason(clip(reason, REMARK_MAX_LENGTH));
        projectDispatchMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private ProjectDispatchDO validateDispatchExists(Long id) {
        ProjectDispatchDO dispatch = id == null ? null : projectDispatchMapper.selectById(id);
        if (dispatch == null) {
            throw exception(DISPATCH_NOT_EXISTS);
        }
        assertProjectVisible(projectMapper.selectById(dispatch.getProjectId()));
        return dispatch;
    }

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        assertProjectVisible(project);
        if (Objects.equals(project.getStatus(), PROJECT_STATUS_CANCELLED)) {
            throw exception(DISPATCH_PROJECT_CANCELLED);
        }
        return project;
    }

    /** 同一项目同一阶段只能有一张未作废派工单（与唯一索引 uk_biz_dispatch_slot 条件一致） */
    private void validateSlotFree(Long projectId, String stageName, Long excludeId) {
        if (stageName == null || stageName.isBlank()) {
            throw exception(DISPATCH_STAGE_REQUIRED);
        }
        List<ProjectDispatchDO> occupied = projectDispatchMapper.selectActiveList(projectId, stageName.trim(), excludeId);
        if (!occupied.isEmpty()) {
            throw exception(DISPATCH_STAGE_OCCUPIED, stageName.trim(), occupied.get(0).getDispatchNo());
        }
    }

    private Integer resolveStageSort(Long projectId, String stageName, Integer stageSort) {
        if (stageSort != null) {
            return stageSort;
        }
        String target = stageName == null ? null : stageName.trim();
        for (ProjectTaskDO task : projectTaskMapper.selectListByProjectId(projectId)) {
            if (Objects.equals(task.getStageName(), target)) {
                return task.getStageSort() == null ? 0 : task.getStageSort();
            }
        }
        return 0;
    }

    private void ensureStatus(ProjectDispatchDO dispatch, Set<Integer> allowed, String action) {
        Integer status = dispatch.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(DISPATCH_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private void fillHead(List<ProjectDispatchDO> list, List<ProjectDispatchRespVO> vos) {
        if (list.isEmpty() || vos.isEmpty()) {
            return;
        }
        List<Long> projectIds = list.stream().map(ProjectDispatchDO::getProjectId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, ProjectDO> projects = projectIds.isEmpty() ? Collections.emptyMap()
                : projectMapper.selectByIds(projectIds).stream()
                        .collect(Collectors.toMap(ProjectDO::getId, Function.identity(), (a, b) -> a));
        Set<Long> userIds = list.stream()
                .flatMap(row -> Stream.of(row.getAssignerId(), row.getWorkerUserId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);

        for (int i = 0; i < list.size(); i++) {
            ProjectDispatchDO dispatch = list.get(i);
            ProjectDispatchRespVO vo = vos.get(i);
            ProjectDO project = projects.get(dispatch.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            vo.setStatusLabel(statusLabel(dispatch.getStatus()));
            vo.setWorkerTypeLabel(dispatch.getWorkerType() == null ? null
                    : WORKER_TYPE_LABELS.getOrDefault(dispatch.getWorkerType(), "未知"));
            AdminUserRespDTO assigner = dispatch.getAssignerId() == null ? null
                    : users.get(dispatch.getAssignerId());
            if (assigner != null) {
                vo.setAssignerName(assigner.getNickname());
            }
            // 外部师傅没有 userId，workerName 就是唯一的名字来源；内部员工优先显示快照名
            if (vo.getWorkerName() == null && dispatch.getWorkerUserId() != null) {
                AdminUserRespDTO worker = users.get(dispatch.getWorkerUserId());
                if (worker != null) {
                    vo.setWorkerName(worker.getNickname());
                }
            }
        }
    }

    private static String trimToNull(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    /**
     * 派工单号：PG + yyyyMMdd + 4 位当日序号
     *
     * 必须在本事务内调用（带 FOR UPDATE），外层要能接住唯一索引冲突后重试。
     */
    private String nextDispatchNo() {
        String prefix = NO_PREFIX + LocalDate.now().format(DATE_FMT);
        ProjectDispatchDO last = projectDispatchMapper.selectLastByNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getDispatchNo() != null && last.getDispatchNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getDispatchNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextDispatchNo][单号后缀非数字，重置序号] dispatchNo={}", last.getDispatchNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextDispatchNo][当日派工单号已用尽] prefix={}", prefix);
            throw exception(DISPATCH_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

}
