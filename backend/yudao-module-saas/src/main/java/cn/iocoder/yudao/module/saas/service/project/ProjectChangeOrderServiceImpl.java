/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectChangeOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectChangeOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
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
 * 项目变更单 Service 实现
 *
 * 单据是现场变更的凭据：草稿阶段可以反复改，提交客户确认后内容冻结，
 * 确认 / 拒绝的备注与时间必须随结论一起落库，事后补录不算留痕。
 */
@Service
@Validated
@Slf4j
public class ProjectChangeOrderServiceImpl implements ProjectChangeOrderService {

    private static final String NO_PREFIX = "CO";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int REMARK_MAX_LENGTH = 500;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿",
            STATUS_PENDING_CONFIRM, "待客户确认",
            STATUS_CONFIRMED, "已确认",
            STATUS_REJECTED, "已拒绝",
            STATUS_CANCELLED, "已取消");

    private static final Map<String, String> TYPE_LABELS = Map.of(
            "add", "增项",
            "reduce", "减项",
            "brand", "换品牌",
            "other", "其他");

    /** 可编辑的状态：只有草稿（提交确认后内容冻结） */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_DRAFT);
    /** 可作废的状态：结论态（已确认 / 已拒绝）不可作废 */
    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_PENDING_CONFIRM);
    /** 可逻辑删除的状态：草稿 / 已取消；结论态单据保留可查，不允许删除 */
    private static final Set<Integer> DELETABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_CANCELLED);

    private static final int PROJECT_STATUS_CANCELLED = 4;

    @Resource
    private ProjectChangeOrderMapper changeOrderMapper;
    @Resource
    private ProjectMapper projectMapper;

    // ==================== 创建 / 修改 ====================

    @Override
    public Long createChangeOrder(ChangeOrderSaveReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());
        validateChangeType(reqVO.getChangeType());

        ProjectChangeOrderDO order = new ProjectChangeOrderDO();
        order.setProjectId(project.getId());
        order.setDeptId(project.getDeptId());
        order.setTitle(clip(reqVO.getTitle(), 128));
        order.setChangeType(reqVO.getChangeType().trim());
        order.setAmount(reqVO.getAmount() == null ? BigDecimal.ZERO : reqVO.getAmount());
        order.setDescription(clip(reqVO.getDescription(), 2000));
        order.setItemsJson(toJsonArray(reqVO.getItems()));
        order.setStatus(STATUS_DRAFT);
        order.setChangeNo(nextChangeOrderNo());
        changeOrderMapper.insert(order);
        log.info("[createChangeOrder][变更单 {} 创建成功，项目={}，类型={}]", order.getChangeNo(),
                project.getId(), order.getChangeType());
        return order.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateChangeOrder(ChangeOrderSaveReqVO reqVO) {
        ProjectChangeOrderDO order = validateOrderExists(reqVO.getId());
        ensureStatus(order, EDITABLE_STATUS, "修改变更单");
        ProjectDO project = validateProject(reqVO.getProjectId());
        validateChangeType(reqVO.getChangeType());

        ProjectChangeOrderDO updateObj = new ProjectChangeOrderDO();
        updateObj.setId(order.getId());
        updateObj.setProjectId(project.getId());
        updateObj.setDeptId(project.getDeptId());
        updateObj.setTitle(clip(reqVO.getTitle(), 128));
        updateObj.setChangeType(reqVO.getChangeType().trim());
        updateObj.setAmount(reqVO.getAmount() == null ? BigDecimal.ZERO : reqVO.getAmount());
        updateObj.setDescription(clip(reqVO.getDescription(), 2000));
        updateObj.setItemsJson(toJsonArray(reqVO.getItems()));
        changeOrderMapper.updateById(updateObj);
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<ChangeOrderRespVO> getChangeOrderPage(ChangeOrderPageReqVO reqVO) {
        PageResult<ProjectChangeOrderDO> page = changeOrderMapper.selectPage(reqVO);
        PageResult<ChangeOrderRespVO> result = BeanUtils.toBean(page, ChangeOrderRespVO.class);
        fillHead(page.getList(), result.getList());
        return result;
    }

    @Override
    public ChangeOrderRespVO getChangeOrder(Long id) {
        ProjectChangeOrderDO order = validateOrderExists(id);
        ChangeOrderRespVO vo = BeanUtils.toBean(order, ChangeOrderRespVO.class);
        fillHead(List.of(order), List.of(vo));
        vo.setItems(parseItems(order.getItemsJson()));
        return vo;
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitChangeOrder(Long id) {
        ProjectChangeOrderDO order = validateOrderExists(id);
        ensureStatus(order, EDITABLE_STATUS, "提交客户确认");

        ProjectChangeOrderDO updateObj = new ProjectChangeOrderDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_PENDING_CONFIRM);
        changeOrderMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmChangeOrder(ChangeOrderConfirmReqVO reqVO) {
        ProjectChangeOrderDO order = validateOrderExists(reqVO.getId());
        ensureStatus(order, Set.of(STATUS_PENDING_CONFIRM), "客户确认");

        ProjectChangeOrderDO updateObj = new ProjectChangeOrderDO();
        updateObj.setId(order.getId());
        updateObj.setStatus(STATUS_CONFIRMED);
        updateObj.setConfirmRemark(clip(reqVO.getConfirmRemark(), REMARK_MAX_LENGTH));
        updateObj.setConfirmTime(LocalDateTime.now());
        changeOrderMapper.updateById(updateObj);
        log.info("[confirmChangeOrder][变更单 {} 已确认]", order.getChangeNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectChangeOrder(ChangeOrderConfirmReqVO reqVO) {
        ProjectChangeOrderDO order = validateOrderExists(reqVO.getId());
        ensureStatus(order, Set.of(STATUS_PENDING_CONFIRM), "拒绝变更单");

        ProjectChangeOrderDO updateObj = new ProjectChangeOrderDO();
        updateObj.setId(order.getId());
        updateObj.setStatus(STATUS_REJECTED);
        updateObj.setConfirmRemark(clip(reqVO.getConfirmRemark(), REMARK_MAX_LENGTH));
        updateObj.setConfirmTime(LocalDateTime.now());
        changeOrderMapper.updateById(updateObj);
        log.info("[rejectChangeOrder][变更单 {} 已拒绝]", order.getChangeNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelChangeOrder(Long id) {
        ProjectChangeOrderDO order = validateOrderExists(id);
        ensureStatus(order, CANCELLABLE_STATUS, "作废变更单");

        ProjectChangeOrderDO updateObj = new ProjectChangeOrderDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_CANCELLED);
        changeOrderMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteChangeOrder(Long id) {
        ProjectChangeOrderDO order = validateOrderExists(id);
        ensureStatus(order, DELETABLE_STATUS, "删除变更单");
        changeOrderMapper.deleteById(id);
    }

    // ==================== 私有方法 ====================

    private ProjectChangeOrderDO validateOrderExists(Long id) {
        ProjectChangeOrderDO order = id == null ? null : changeOrderMapper.selectById(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        assertProjectVisible(projectMapper.selectById(order.getProjectId()));
        return order;
    }

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        assertProjectVisible(project);
        if (Objects.equals(project.getStatus(), PROJECT_STATUS_CANCELLED)) {
            throw exception(CHANGE_ORDER_PROJECT_CANCELLED);
        }
        return project;
    }

    /** 按项目锚点做部门归属校验：跨门店/空部门项目抛业务错误（非 500） */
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

    private static void validateChangeType(String changeType) {
        if (changeType == null || changeType.isBlank() || !CHANGE_TYPES.contains(changeType.trim())) {
            throw exception(CHANGE_ORDER_TYPE_INVALID);
        }
    }

    private void ensureStatus(ProjectChangeOrderDO order, Set<Integer> allowed, String action) {
        Integer status = order.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(CHANGE_ORDER_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    /** 列表头字段：项目名一次查完（不在循环里逐条查） */
    private void fillHead(List<ProjectChangeOrderDO> list, List<ChangeOrderRespVO> vos) {
        if (list.isEmpty() || vos.isEmpty()) {
            return;
        }
        List<Long> projectIds = list.stream().map(ProjectChangeOrderDO::getProjectId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, ProjectDO> projects = projectIds.isEmpty() ? Collections.emptyMap()
                : projectMapper.selectByIds(projectIds).stream()
                        .collect(Collectors.toMap(ProjectDO::getId, Function.identity(), (a, b) -> a));

        for (int i = 0; i < list.size(); i++) {
            ProjectChangeOrderDO order = list.get(i);
            ChangeOrderRespVO vo = vos.get(i);
            ProjectDO project = projects.get(order.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            vo.setStatusLabel(statusLabel(order.getStatus()));
            vo.setChangeTypeLabel(order.getChangeType() == null ? null : TYPE_LABELS.get(order.getChangeType()));
        }
    }

    private static String toJsonArray(List<ChangeOrderItemVO> items) {
        if (items == null || items.isEmpty()) {
            return "[]";
        }
        List<ChangeOrderItemVO> cleaned = new ArrayList<>(items.size());
        for (ChangeOrderItemVO item : items) {
            if (item == null) {
                continue;
            }
            boolean blank = (item.getName() == null || item.getName().isBlank())
                    && (item.getOldModel() == null || item.getOldModel().isBlank())
                    && (item.getNewModel() == null || item.getNewModel().isBlank())
                    && item.getQty() == null && item.getAmount() == null;
            if (!blank) {
                cleaned.add(item);
            }
        }
        return JsonUtils.toJsonString(cleaned);
    }

    private static List<ChangeOrderItemVO> parseItems(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<ChangeOrderItemVO> list = JsonUtils.parseArray(json, ChangeOrderItemVO.class);
            return list == null ? List.of() : list;
        } catch (Exception e) {
            log.warn("[parseItems][变更明细 JSON 解析失败]{}", json, e);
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
     * 变更单号：CO + yyyyMMdd + 4 位当日序号
     *
     * 必须在事务内调用（带 FOR UPDATE）；表上暂无单号唯一索引，
     * 极端并发撞号时靠唯一约束/主流程兜底，正常并发下当日序号不会重复。
     */
    private String nextChangeOrderNo() {
        String prefix = NO_PREFIX + LocalDate.now().format(DATE_FMT);
        ProjectChangeOrderDO last = changeOrderMapper.selectLastByNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getChangeNo() != null
                && last.getChangeNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getChangeNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextChangeOrderNo][单号后缀非数字，重置序号] changeNo={}", last.getChangeNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextChangeOrderNo][当日变更单号已用尽] prefix={}", prefix);
            throw exception(CHANGE_ORDER_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

}
