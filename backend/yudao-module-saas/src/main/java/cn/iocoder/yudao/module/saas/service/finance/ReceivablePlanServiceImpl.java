/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivableAgingBucketVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanReceiveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanSummaryRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.ReceivablePlanDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.ReceivablePlanMapper;
import cn.iocoder.yudao.module.saas.enums.DataScopeEnum;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.finance.ReceivableErrorCode.*;

/**
 * 应收台账 Service
 *
 * 状态机：
 *  - 新建：1 待收，receivedAmount = 0
 *  - 收款登记：累加 receivedAmount；收满 → 3 已收清，否则保持 2 部分收款
 *  - 作废：仅 receivedAmount = 0 的待收 / 部分收款节点 → 4 已取消
 *  - 删除：待收未收款 或 已取消，逻辑删除
 *
 * 逾期天数、未收余额、账龄桶均为读取时派生，不落库；汇总聚合在应用层做 BigDecimal 累加，
 * 不写 SUM 原生 SQL，避免金额类型被驱动转成 Double。
 */
@Service
@Validated
@Slf4j
public class ReceivablePlanServiceImpl implements ReceivablePlanService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    /** 状态：1 待收 */
    private static final int STATUS_PENDING = 1;
    /** 状态：2 部分收款 */
    private static final int STATUS_PARTIAL = 2;
    /** 状态：3 已收清 */
    private static final int STATUS_SETTLED = 3;
    /** 状态：4 已取消 */
    private static final int STATUS_CANCELLED = 4;

    /** 合法收款节点 */
    private static final Set<String> STAGES = Set.of("deposit", "progress", "final", "other");

    /** 账龄桶固定顺序：未到期 / 1-30天 / 31-60天 / 61-90天 / 90天以上 */
    private static final List<String> AGING_BUCKETS =
            List.of("未到期", "1-30天", "31-60天", "61-90天", "90天以上");

    @Resource
    private ReceivablePlanMapper receivablePlanMapper;

    // ==================== 写 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPlan(ReceivablePlanSaveReqVO reqVO) {
        validateCommon(reqVO);
        ReceivablePlanDO plan = new ReceivablePlanDO();
        plan.setPlanName(reqVO.getPlanName().trim());
        plan.setStage(normalizeStage(reqVO.getStage()));
        plan.setAmount(reqVO.getAmount());
        plan.setCustomerId(reqVO.getCustomerId());
        plan.setProjectId(reqVO.getProjectId());
        plan.setContractId(reqVO.getContractId());
        plan.setDueDate(reqVO.getDueDate());
        plan.setRemark(reqVO.getRemark());
        plan.setDeptId(resolveDeptId());
        plan.setStatus(STATUS_PENDING);
        plan.setReceivedAmount(ZERO);
        receivablePlanMapper.insert(plan);
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlan(ReceivablePlanSaveReqVO reqVO) {
        ReceivablePlanDO old = validateExists(reqVO.getId());
        assertDeptAllowed(old.getDeptId());
        if (!isOpen(old.getStatus())) {
            throw exception(RECEIVABLE_NOT_EDITABLE);
        }
        validateCommon(reqVO);
        // 已收部分不能被应收金额压穿：新应收金额至少要覆盖已收金额
        if (reqVO.getAmount().compareTo(old.getReceivedAmount()) < 0) {
            throw exception(RECEIVABLE_AMOUNT_LESS_THAN_RECEIVED);
        }
        receivablePlanMapper.update(null, new LambdaUpdateWrapper<ReceivablePlanDO>()
                .eq(ReceivablePlanDO::getId, old.getId())
                .set(ReceivablePlanDO::getPlanName, reqVO.getPlanName().trim())
                .set(ReceivablePlanDO::getStage, normalizeStage(reqVO.getStage()))
                .set(ReceivablePlanDO::getAmount, reqVO.getAmount())
                .set(ReceivablePlanDO::getCustomerId, reqVO.getCustomerId())
                .set(ReceivablePlanDO::getProjectId, reqVO.getProjectId())
                .set(ReceivablePlanDO::getContractId, reqVO.getContractId())
                .set(ReceivablePlanDO::getDueDate, reqVO.getDueDate())
                .set(ReceivablePlanDO::getRemark, reqVO.getRemark()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void registerReceive(ReceivablePlanReceiveReqVO reqVO) {
        ReceivablePlanDO old = validateExists(reqVO.getId());
        assertDeptAllowed(old.getDeptId());
        if (!isOpen(old.getStatus())) {
            throw exception(RECEIVE_NOT_ALLOWED);
        }
        BigDecimal amount = reqVO.getAmount();
        if (amount.stripTrailingZeros().scale() > 2) {
            throw exception(RECEIVABLE_AMOUNT_SCALE_INVALID);
        }
        BigDecimal newReceived = old.getReceivedAmount().add(amount);
        if (newReceived.compareTo(old.getAmount()) > 0) {
            throw exception(RECEIVE_OVERFLOW);
        }
        int newStatus = newReceived.compareTo(old.getAmount()) == 0 ? STATUS_SETTLED : STATUS_PARTIAL;
        LocalDateTime receiveTime = reqVO.getReceiveTime() != null ? reqVO.getReceiveTime() : LocalDateTime.now();
        receivablePlanMapper.update(null, new LambdaUpdateWrapper<ReceivablePlanDO>()
                .eq(ReceivablePlanDO::getId, old.getId())
                .set(ReceivablePlanDO::getReceivedAmount, newReceived)
                .set(ReceivablePlanDO::getStatus, newStatus)
                .set(ReceivablePlanDO::getReceiveTime, receiveTime));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelPlan(Long id) {
        ReceivablePlanDO old = validateExists(id);
        assertDeptAllowed(old.getDeptId());
        // 已收清或已有收款记录都不允许作废：作废会冲掉应收台账，历史收款无法对平
        if (old.getReceivedAmount().compareTo(ZERO) > 0 || isStatus(old.getStatus(), STATUS_SETTLED)) {
            throw exception(RECEIVABLE_CANCEL_NOT_ALLOWED);
        }
        receivablePlanMapper.update(null, new LambdaUpdateWrapper<ReceivablePlanDO>()
                .eq(ReceivablePlanDO::getId, id)
                .set(ReceivablePlanDO::getStatus, STATUS_CANCELLED));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlan(Long id) {
        ReceivablePlanDO old = validateExists(id);
        assertDeptAllowed(old.getDeptId());
        boolean canDelete = isStatus(old.getStatus(), STATUS_CANCELLED)
                || (isOpen(old.getStatus()) && old.getReceivedAmount().compareTo(ZERO) == 0);
        if (!canDelete) {
            throw exception(RECEIVABLE_DELETE_NOT_ALLOWED);
        }
        receivablePlanMapper.deleteById(id);
    }

    // ==================== 读 ====================

    @Override
    public ReceivablePlanRespVO getPlan(Long id) {
        return toRespVO(validateExists(id));
    }

    @Override
    public PageResult<ReceivablePlanRespVO> getPlanPage(ReceivablePlanPageReqVO reqVO) {
        PageResult<ReceivablePlanDO> page = receivablePlanMapper.selectPage(reqVO);
        List<ReceivablePlanRespVO> list = page.getList().stream()
                .map(ReceivablePlanServiceImpl::toRespVO)
                .collect(Collectors.toList());
        return new PageResult<>(list, page.getTotal());
    }

    /** DO → RespVO，补齐派生字段：未收余额 / 是否逾期 / 逾期天数 / 账龄桶 */
    private static ReceivablePlanRespVO toRespVO(ReceivablePlanDO plan) {
        LocalDate today = LocalDate.now();
        ReceivablePlanRespVO vo = BeanUtils.toBean(plan, ReceivablePlanRespVO.class);
        vo.setOutstanding(plan.getAmount().subtract(plan.getReceivedAmount()));
        vo.setOverdue(isOverdue(plan, today));
        vo.setOverdueDays((int) overdueDays(plan, today));
        vo.setAgingBucket(agingBucket(plan, today));
        return vo;
    }

    @Override
    public ReceivablePlanSummaryRespVO getSummary(Long projectId, Long customerId) {
        List<ReceivablePlanDO> list = receivablePlanMapper.selectListForSummary(projectId, customerId);
        LocalDate today = LocalDate.now();

        BigDecimal totalAmount = ZERO;
        BigDecimal receivedAmount = ZERO;
        BigDecimal outstandingAmount = ZERO;
        BigDecimal overdueAmount = ZERO;
        long overdueCount = 0;

        Map<String, BigDecimal> agingAmount = new LinkedHashMap<>();
        Map<String, Long> agingCount = new LinkedHashMap<>();
        for (String bucket : AGING_BUCKETS) {
            agingAmount.put(bucket, ZERO);
            agingCount.put(bucket, 0L);
        }

        for (ReceivablePlanDO plan : list) {
            if (isStatus(plan.getStatus(), STATUS_CANCELLED)) {
                continue;
            }
            totalAmount = totalAmount.add(plan.getAmount());
            receivedAmount = receivedAmount.add(plan.getReceivedAmount());

            if (!isOpen(plan.getStatus())) {
                continue;
            }
            BigDecimal outstanding = plan.getAmount().subtract(plan.getReceivedAmount());
            outstandingAmount = outstandingAmount.add(outstanding);

            String bucket = agingBucket(plan, today);
            agingAmount.merge(bucket, outstanding, BigDecimal::add);
            agingCount.merge(bucket, 1L, Long::sum);

            if (isOverdue(plan, today)) {
                overdueAmount = overdueAmount.add(outstanding);
                overdueCount++;
            }
        }

        ReceivablePlanSummaryRespVO summary = new ReceivablePlanSummaryRespVO();
        summary.setTotalAmount(totalAmount);
        summary.setReceivedAmount(receivedAmount);
        summary.setOutstandingAmount(outstandingAmount);
        summary.setOverdueAmount(overdueAmount);
        summary.setOverdueCount(overdueCount);

        List<ReceivableAgingBucketVO> aging = new ArrayList<>();
        for (String bucket : AGING_BUCKETS) {
            ReceivableAgingBucketVO item = new ReceivableAgingBucketVO();
            item.setBucket(bucket);
            item.setAmount(agingAmount.get(bucket));
            item.setCount(agingCount.get(bucket));
            aging.add(item);
        }
        summary.setAging(aging);
        return summary;
    }

    // ==================== 派生计算 ====================

    /** 是否逾期：未收清且应收日期早于今天 */
    private static boolean isOverdue(ReceivablePlanDO plan, LocalDate today) {
        return isOpen(plan.getStatus())
                && plan.getDueDate() != null
                && plan.getDueDate().isBefore(today);
    }

    /** 逾期天数：未逾期为 0 */
    public static long overdueDays(ReceivablePlanDO plan, LocalDate today) {
        if (!isOverdue(plan, today)) {
            return 0;
        }
        return ChronoUnit.DAYS.between(plan.getDueDate(), today);
    }

    /** 账龄桶：已收清 / 已取消单独返回；未收清按逾期天数归入 5 个固定桶 */
    private static String agingBucket(ReceivablePlanDO plan, LocalDate today) {
        if (isStatus(plan.getStatus(), STATUS_SETTLED)) {
            return "已结清";
        }
        if (isStatus(plan.getStatus(), STATUS_CANCELLED)) {
            return "已取消";
        }
        LocalDate dueDate = plan.getDueDate();
        if (dueDate == null || !dueDate.isBefore(today)) {
            return AGING_BUCKETS.get(0);
        }
        long days = ChronoUnit.DAYS.between(dueDate, today);
        if (days <= 30) {
            return AGING_BUCKETS.get(1);
        }
        if (days <= 60) {
            return AGING_BUCKETS.get(2);
        }
        if (days <= 90) {
            return AGING_BUCKETS.get(3);
        }
        return AGING_BUCKETS.get(4);
    }

    /** 未收清：待收 / 部分收款 */
    private static boolean isOpen(Integer status) {
        return isStatus(status, STATUS_PENDING) || isStatus(status, STATUS_PARTIAL);
    }

    private static boolean isStatus(Integer status, int expected) {
        return status != null && Integer.valueOf(expected).equals(status);
    }

    // ==================== 校验与工具 ====================

    private ReceivablePlanDO validateExists(Long id) {
        if (id == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        ReceivablePlanDO plan = receivablePlanMapper.selectById(id);
        if (plan == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        return plan;
    }

    private void validateCommon(ReceivablePlanSaveReqVO reqVO) {
        if (!StringUtils.hasText(reqVO.getPlanName())) {
            throw exception(RECEIVABLE_NAME_REQUIRED);
        }
        BigDecimal amount = reqVO.getAmount();
        if (amount == null || amount.compareTo(ZERO) <= 0) {
            throw exception(RECEIVABLE_AMOUNT_INVALID);
        }
        // stripTrailingZeros：12800.500 其实只有两位有效小数，不该被拦
        if (amount.stripTrailingZeros().scale() > 2) {
            throw exception(RECEIVABLE_AMOUNT_SCALE_INVALID);
        }
        if (StringUtils.hasText(reqVO.getStage()) && !STAGES.contains(reqVO.getStage())) {
            throw exception(RECEIVABLE_STAGE_INVALID);
        }
    }

    private String normalizeStage(String stage) {
        return StringUtils.hasText(stage) ? stage : "other";
    }

    /**
     * 写操作的门店归属校验：超管放行；非超管只能操作本部门（含下级）。
     * DeptScopeUtils 抛通用 IllegalArgumentException，这里翻译成应收域错误码。
     */
    private void assertDeptAllowed(Long deptId) {
        if (DeptScopeUtils.getCurrentScope() == DataScopeEnum.ALL) {
            return;
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(RECEIVABLE_DEPT_NO_PERMISSION);
        }
    }

    /**
     * 归属门店：登录用户部门优先，取不到兜底 0（未分配），不落 null 也不抛错，
     * 与方案台账的兜底口径一致。
     */
    private Long resolveDeptId() {
        Long deptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (deptId == null) {
            log.warn("[resolveDeptId][当前账号未分配部门，应收节点归属记为 0（未分配）] userId={}",
                    SecurityFrameworkUtils.getLoginUserId());
            return 0L;
        }
        return deptId;
    }
}
