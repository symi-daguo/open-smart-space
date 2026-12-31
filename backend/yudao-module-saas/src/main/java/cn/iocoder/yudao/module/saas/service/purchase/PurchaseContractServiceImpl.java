/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.saas.enums.PurchaseApprovalActionEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.*;

/**
 * 采购合同 Service 实现
 *
 * 状态机：1 草稿 → 2 生效 → 3 已完结 / 4 已终止；草稿也可直接终止。
 * 两条硬约束：额度（sum(未取消采购单) <= amount，在关联那一刻拦截）、留痕（改金额必写日志）。
 *
 * 并发：两人同时把两张 30 万的单挂到 50 万的合同上，各读到的 usedAmount 都是 0。
 * 用 SELECT ... FOR UPDATE 锁住合同行解决，后到的请求等到前一个提交后再读额度。
 * 读侧组装（供应商名/关联单/留痕/剩余额度）在 PurchaseContractQueryHelper 里。
 */
@Service
@Validated
@Slf4j
public class PurchaseContractServiceImpl implements PurchaseContractService {

    public static final int STATUS_DRAFT = 1;
    public static final int STATUS_EFFECTIVE = 2;
    public static final int STATUS_FINISHED = 3;
    public static final int STATUS_TERMINATED = 4;

    private static final String CONTRACT_NO_PREFIX = "HT";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int CONTRACT_NO_MAX_ATTEMPTS = 3;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    /** pur_order.status = 5 已取消：取消的单不再占用额度 */
    private static final int ORDER_STATUS_CANCELLED = 5;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿", STATUS_EFFECTIVE, "生效",
            STATUS_FINISHED, "已完结", STATUS_TERMINATED, "已终止");

    @Resource
    private PurchaseContractMapper contractMapper;
    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private PurchaseApprovalLogHelper approvalLogHelper;
    @Resource
    private PurchaseContractQueryHelper queryHelper;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 创建 / 修改 ====================

    @Override
    public Long createContract(PurchaseContractSaveReqVO reqVO) {
        validateSupplier(reqVO.getSupplierId());
        BigDecimal amount = validateAmount(reqVO.getAmount());
        validatePeriod(reqVO);

        PurchaseContractDO contract = new PurchaseContractDO();
        contract.setDeptId(reqVO.getDeptId());
        contract.setSupplierId(reqVO.getSupplierId());
        contract.setAmount(amount);
        contract.setUsedAmount(ZERO);
        contract.setSignDate(reqVO.getSignDate());
        contract.setValidFrom(reqVO.getValidFrom());
        contract.setValidTo(reqVO.getValidTo());
        contract.setAttachmentUrl(clip(reqVO.getAttachmentUrl(), 512));
        contract.setStatus(STATUS_DRAFT);
        contract.setRemark(clip(reqVO.getRemark(), 512));

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    contract.setContractNo(nextContractNo());
                    contractMapper.insert(contract);
                    return contract.getId();
                });
                log.info("[createContract][合同 {} 创建成功，金额={}]", contract.getContractNo(), amount);
                return id;
            } catch (DuplicateKeyException e) {
                if (attempt >= CONTRACT_NO_MAX_ATTEMPTS) {
                    log.error("[createContract][合同号连续 {} 次冲突] contractNo={}",
                            attempt, contract.getContractNo());
                    throw exception(CONTRACT_NO_CONFLICT);
                }
                log.warn("[createContract][合同号冲突，重试第 {} 次] contractNo={}",
                        attempt, contract.getContractNo());
                contract.setId(null);
                contract.setContractNo(null);
            }
        }
    }

    /** 只允许草稿：生效后金额与有效期是对外承诺，改它必须走「变更金额」并留痕，不能靠通用 update 悄悄改 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContract(PurchaseContractSaveReqVO reqVO) {
        PurchaseContractDO exists = validateContract(reqVO.getId());
        if (!Objects.equals(exists.getStatus(), STATUS_DRAFT)) {
            throw exception(CONTRACT_UPDATE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        validateSupplier(reqVO.getSupplierId());
        BigDecimal amount = validateAmount(reqVO.getAmount());
        BigDecimal used = nz(contractMapper.selectUsedAmount(exists.getId()));
        // 草稿也可能已经挂了采购单（先挂单后走流程是常见顺序），改额度同样不能低于已占用
        if (amount.compareTo(used) < 0) {
            throw exception(CONTRACT_AMOUNT_BELOW_USED, used.toPlainString());
        }
        validatePeriod(reqVO);

        if (exists.getAmount() != null && exists.getAmount().compareTo(amount) != 0) {
            // 草稿阶段改额度也是「承诺变了」，审计要看得到
            approvalLogHelper.writeAmount(PurchaseApprovalActionEnum.DOC_CONTRACT, exists.getId(),
                    exists.getContractNo(), exists.getAmount(), amount, "草稿阶段修改合同金额");
        }

        PurchaseContractDO updateObj = new PurchaseContractDO();
        updateObj.setId(reqVO.getId());
        updateObj.setDeptId(reqVO.getDeptId());
        updateObj.setSupplierId(reqVO.getSupplierId());
        updateObj.setAmount(amount);
        updateObj.setSignDate(reqVO.getSignDate());
        updateObj.setValidFrom(reqVO.getValidFrom());
        updateObj.setValidTo(reqVO.getValidTo());
        updateObj.setAttachmentUrl(clip(reqVO.getAttachmentUrl(), 512));
        updateObj.setRemark(clip(reqVO.getRemark(), 512));
        contractMapper.updateById(updateObj);
    }

    /** 挂了采购单的合同不能删：删掉后采购单会指向不存在的合同号，额度校验从此失效 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteContract(Long id) {
        PurchaseContractDO exists = validateContract(id);
        if (!Objects.equals(exists.getStatus(), STATUS_DRAFT)
                || !contractMapper.selectOrderRowsByContractId(id).isEmpty()) {
            throw exception(CONTRACT_DELETE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        contractMapper.deleteById(id);
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void effectContract(Long id) {
        transit(id, Set.of(STATUS_DRAFT), STATUS_EFFECTIVE, "生效", PurchaseApprovalActionEnum.EFFECT);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishContract(Long id) {
        transit(id, Set.of(STATUS_EFFECTIVE), STATUS_FINISHED, "完结", PurchaseApprovalActionEnum.FINISH);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void terminateContract(Long id, String reason) {
        transit(id, Set.of(STATUS_DRAFT, STATUS_EFFECTIVE), STATUS_TERMINATED, "终止",
                PurchaseApprovalActionEnum.TERMINATE);
        if (reason != null && !reason.isBlank()) {
            PurchaseContractDO updateObj = new PurchaseContractDO();
            updateObj.setId(id);
            updateObj.setRemark(clip(reason, 512));
            contractMapper.updateById(updateObj);
        }
    }

    private void transit(Long id, Set<Integer> allowed, int target, String action,
                         PurchaseApprovalActionEnum logAction) {
        PurchaseContractDO contract = validateContract(id);
        Integer status = contract.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(CONTRACT_STATUS_FORBIDDEN, statusLabel(status), action);
        }
        if (contractMapper.updateStatusIfMatch(id, status, target) == 0) {
            PurchaseContractDO latest = contractMapper.selectById(id);
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), action + "（状态已被他人变更）");
        }
        approvalLogHelper.write(PurchaseApprovalActionEnum.DOC_CONTRACT, id, contract.getContractNo(), logAction, null);
    }

    // ==================== 金额 ====================

    /** 新额度不得低于已占用：否则已挂的采购单瞬间超额，之后每次关联都会失败，等于把合同锁死 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeAmount(Long id, BigDecimal amount, String reason) {
        PurchaseContractDO contract = lockContract(id);
        BigDecimal newAmount = validateAmount(amount);
        BigDecimal used = nz(contractMapper.selectUsedAmount(id));
        if (newAmount.compareTo(used) < 0) {
            throw exception(CONTRACT_AMOUNT_BELOW_USED, used.toPlainString());
        }

        PurchaseContractDO updateObj = new PurchaseContractDO();
        updateObj.setId(id);
        updateObj.setAmount(newAmount);
        contractMapper.updateById(updateObj);
        approvalLogHelper.writeAmount(PurchaseApprovalActionEnum.DOC_CONTRACT, id,
                contract.getContractNo(), contract.getAmount(), newAmount, reason);
        log.info("[changeAmount][合同 {} 额度 {} → {}]", contract.getContractNo(), contract.getAmount(), newAmount);
    }

    // ==================== 关联采购单 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void linkOrder(Long id, Long orderId) {
        // 先锁合同行再读额度：不锁的话两个并发关联都读到同一个旧 usedAmount，双双通过
        PurchaseContractDO contract = lockContract(id);
        Integer status = contract.getStatus();
        if (!Objects.equals(status, STATUS_EFFECTIVE) && !Objects.equals(status, STATUS_DRAFT)) {
            throw exception(CONTRACT_STATUS_FORBIDDEN, statusLabel(status), "关联采购单");
        }

        PurchaseContractMapper.ContractOrderRow order = contractMapper.selectOrderRow(orderId);
        if (order == null) {
            throw exception(CONTRACT_ORDER_NOT_EXISTS, String.valueOf(orderId));
        }
        if (Objects.equals(order.getStatus(), ORDER_STATUS_CANCELLED)) {
            throw exception(CONTRACT_ORDER_CANCELLED, order.getOrderNo());
        }
        if (order.getContractId() != null && !Objects.equals(order.getContractId(), id)) {
            throw exception(CONTRACT_ORDER_ALREADY_BOUND, order.getOrderNo());
        }
        BigDecimal used = nz(contractMapper.selectUsedAmount(id));
        BigDecimal orderAmount = nz(order.getTotalAmount());
        BigDecimal amount = nz(contract.getAmount());
        BigDecimal after = used.add(orderAmount);
        if (after.compareTo(amount) > 0) {
            throw exception(CONTRACT_AMOUNT_EXCEED, contract.getContractNo(),
                    amount.toPlainString(), used.toPlainString(), orderAmount.toPlainString(),
                    after.subtract(amount).toPlainString());
        }
        contractMapper.bindOrder(orderId, id);
        refreshUsedAmount(id);
        approvalLogHelper.write(PurchaseApprovalActionEnum.DOC_CONTRACT, id, contract.getContractNo(),
                PurchaseApprovalActionEnum.LINK_ORDER, "关联采购单 " + order.getOrderNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlinkOrder(Long id, Long orderId) {
        PurchaseContractDO contract = validateContract(id);
        // 先锁合同行再改关联：不锁的话，同一时刻有人 linkOrder 正在「读额度 → 写关联」，
        // 解绑会把对方刚算好的 used_amount 覆盖掉（link 那边也是先 lockContract 再算的）
        lockContract(id);
        if (contractMapper.unbindOrder(orderId, id) == 0) {
            throw exception(CONTRACT_ORDER_NOT_IN_CONTRACT, String.valueOf(orderId));
        }
        refreshUsedAmount(id);
        log.info("[unlinkOrder][合同 {} 解绑采购单 {}]", contract.getContractNo(), orderId);
    }

    /** 重算 used_amount：冗余字段只能由这里改，任何一次关联/解绑之后都要调 */
    private void refreshUsedAmount(Long contractId) {
        BigDecimal used = nz(contractMapper.selectUsedAmount(contractId));
        PurchaseContractDO updateObj = new PurchaseContractDO();
        updateObj.setId(contractId);
        updateObj.setUsedAmount(used.setScale(2, RoundingMode.HALF_UP));
        contractMapper.updateById(updateObj);
    }

    // ==================== 读 ====================

    @Override
    public PurchaseContractRespVO getContract(Long id) {
        return queryHelper.getContract(validateContract(id));
    }

    @Override
    public PageResult<PurchaseContractRespVO> getContractPage(PurchaseContractPageReqVO reqVO) {
        // 数据范围收束：不传 deptId 时限定到本部门（及其下级），而不是返回全租户。
        // 合同价是每家门店的底牌，原来改成 deptId 就能读别家的采购价。
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return queryHelper.getPage(reqVO);
    }

    // ==================== 私有方法 ====================

    private PurchaseContractDO validateContract(Long id) {
        PurchaseContractDO contract = id == null ? null : contractMapper.selectById(id);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        assertContractDept(contract.getDeptId());
        return contract;
    }

    /** 合同详情 / 修改 / 删除 / 变更共用的门店归属校验，越权转采购合同业务错误码 */
    private static void assertContractDept(Long deptId) {
        if (SecurityFrameworkUtils.getLoginUserId() == null) {
            return;
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(CONTRACT_DEPT_NO_PERMISSION);
        }
    }

    /**
     * 锁合同行并返回最新快照
     *
     * 用 selectList + last("FOR UPDATE") 而不是 selectOne：与全局约定一致
     * （MP 3.5.17 的 selectOne 在 PG 下会偶发游标已关闭），同时借行锁把
     * 「读额度 → 写关联」这段临界区串行化。
     */
    private PurchaseContractDO lockContract(Long id) {
        List<PurchaseContractDO> list = contractMapper.selectList(new LambdaQueryWrapperX<PurchaseContractDO>()
                .eq(PurchaseContractDO::getId, id)
                .last("LIMIT 1 FOR UPDATE"));
        if (list.isEmpty()) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return list.get(0);
    }

    private void validateSupplier(Long supplierId) {
        SupplierDO supplier = supplierId == null ? null : supplierMapper.selectById(supplierId);
        if (supplier == null) {
            throw exception(REQUISITION_SUPPLIER_NOT_EXISTS);
        }
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw exception(CONTRACT_AMOUNT_INVALID);
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private void validatePeriod(PurchaseContractSaveReqVO reqVO) {
        if (reqVO.getValidFrom() != null && reqVO.getValidTo() != null
                && reqVO.getValidTo().isBefore(reqVO.getValidFrom())) {
            throw exception(CONTRACT_PERIOD_INVALID);
        }
    }

    /** 合同号：HT + yyyyMMdd + 4 位当日序号 */
    private String nextContractNo() {
        String prefix = CONTRACT_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        PurchaseContractDO last = contractMapper.selectLastByContractNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getContractNo() != null
                && last.getContractNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getContractNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextContractNo][单号后缀非数字，重置序号] contractNo={}", last.getContractNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextContractNo][当日合同号已用尽] prefix={}", prefix);
            throw exception(CONTRACT_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

}
