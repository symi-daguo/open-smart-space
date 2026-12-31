/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractPaymentRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractTemplateDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractTemplateMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.saas.service.contract.support.ContractLogs;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_DEPT_FORBIDDEN;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_NO_CONFLICT;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_STATUS_FORBIDDEN;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;

/**
 * 电子合同 Service 实现（单据链路）
 *
 * 单号 CONTRACT_NO = HT + yyyyMMdd + 4 位当日序号，并发处理与验收单同一套：
 *   uk_ele_contract_no(tenant_id, contract_no) 是最终保证，
 *   撞号时用 TransactionTemplate 把「取号 + 插单」整个短事务回滚再重试。
 * 刻意不加 @Transactional：重试必须发生在事务**外面**，
 * 否则第一次失败会把外层事务标记成 rollback-only，后面几次重试一定一起回滚。
 */
@Service
@Validated
@Slf4j
public class EleContractServiceImpl implements EleContractService {

    private static final String NO_PREFIX = "HT";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int NO_MAX_ATTEMPTS = 3;
    private static final long MAX_SEQ = 9999L;
    private static final int TITLE_MAX_LENGTH = 200;

    @Resource
    private EleContractMapper contractMapper;
    @Resource
    private EleContractTemplateMapper templateMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private VoucherMapper voucherMapper;
    @Resource
    private EleContractTemplateService templateService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 查 ====================

    @Override
    public PageResult<EleContractRespVO> getContractPage(EleContractPageReqVO reqVO) {
        // 部门收束在 Mapper 里做（DeptScopeUtils.applyDeptScope）：
        // 不传 deptId 不等于不限，而是限定到本部门 + 所有下级
        PageResult<EleContractDO> page = contractMapper.selectPage(reqVO);
        List<EleContractRespVO> list = buildRespList(page.getList());
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public EleContractRespVO getContract(Long id) {
        EleContractDO contract = getContractForWrite(id);
        List<EleContractRespVO> list = buildRespList(Collections.singletonList(contract));
        return list.get(0);
    }

    // ==================== 写 ====================

    @Override
    public Long createContract(EleContractSaveReqVO reqVO) {
        // 模板必须存在且启用：用停用的模板签合同，等于用废止版的条款
        EleContractTemplateDO template = templateService.validateTemplateEnabled(reqVO.getTemplateId());
        EleContractDO contract = new EleContractDO();
        contract.setTemplateId(template.getId());
        contract.setTitle(reqVO.getTitle().trim());
        contract.setCustomerId(reqVO.getCustomerId());
        contract.setProjectId(reqVO.getProjectId());
        contract.setPlanId(reqVO.getPlanId());
        // 金额在建合同时快照下来：签署后方案再改折扣，不能影响已签合同的对账金额
        contract.setContractAmount(resolveContractAmount(reqVO.getPlanId()));
        contract.setFieldValuesJson(toJson(reqVO.getFieldValues()));
        contract.setStatus(ContractStatusEnum.DRAFT.getStatus());
        contract.setDeptId(resolveDeptId(reqVO.getDeptId()));

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        for (int attempt = 1; attempt <= NO_MAX_ATTEMPTS; attempt++) {
            try {
                Long id = txTemplate.execute(status -> {
                    contract.setContractNo(generateContractNo());
                    contractMapper.insert(contract);
                    return contract.getId();
                });
                return id;
            } catch (DuplicateKeyException e) {
                // 两个人同时建合同算到了同一个序号：回滚重来，序号会变
                log.warn("[createContract][第 {} 次取号撞号，重试]", attempt);
            }
        }
        throw exception(CONTRACT_NO_CONFLICT);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContract(EleContractSaveReqVO reqVO) {
        EleContractDO old = getContractForWrite(reqVO.getId());
        if (ContractStatusEnum.isSigned(old.getStatus()) || ContractStatusEnum.isVoided(old.getStatus())) {
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    ContractStatusEnum.labelOf(old.getStatus()), "修改");
        }
        templateService.validateTemplateEnabled(reqVO.getTemplateId());

        EleContractDO updateObj = new EleContractDO();
        updateObj.setId(old.getId());
        updateObj.setTemplateId(reqVO.getTemplateId());
        updateObj.setTitle(reqVO.getTitle().trim());
        updateObj.setCustomerId(reqVO.getCustomerId());
        updateObj.setProjectId(reqVO.getProjectId());
        updateObj.setPlanId(reqVO.getPlanId());
        updateObj.setContractAmount(resolveContractAmount(reqVO.getPlanId()));
        updateObj.setFieldValuesJson(toJson(reqVO.getFieldValues()));
        if (reqVO.getDeptId() != null) {
            updateObj.setDeptId(reqVO.getDeptId());
        }
        // 已经生成过 PDF 的（status=2）改内容必须把 PDF 作废：
        // 内容变了但 pdf_url 还指着旧的，用户点签署签的是一份「标题和内容对不上」的文件
        if (Objects.equals(ContractStatusEnum.PENDING_SIGN.getStatus(), old.getStatus())) {
            updateObj.setStatus(ContractStatusEnum.DRAFT.getStatus());
            updateObj.setPdfUrl("");
            updateObj.setContentHash("");
            log.info("[updateContract][合同 {} 内容变更，已回退到草稿并作废旧 PDF]", old.getContractNo());
        }
        contractMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidContract(Long id, String reason) {
        EleContractDO contract = getContractForWrite(id);
        if (!ContractStatusEnum.isVoidable(contract.getStatus())) {
            // 已签署不可作废：客户手里那份和库里这份必须一致，
            // 真要终止应该走「另签一份解除协议」，而不是把已签的合同标记作废
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    ContractStatusEnum.labelOf(contract.getStatus()), "作废");
        }
        int rows = contractMapper.updateVoidedIfDraftOrPending(id, String.valueOf(SecurityFrameworkUtils.getLoginUserId()));
        if (rows == 0) {
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    ContractStatusEnum.labelOf(contract.getStatus()), "作废");
        }
        // 作废也是一次「对合同的动作」，必须留下痕迹：谁、什么时候、为什么
        EleContractDO logObj = new EleContractDO();
        logObj.setId(id);
        logObj.setSignLogJson(ContractLogs.append(contract.getSignLogJson(), ContractLogs.ACTION_VOID,
                contract.getContentHash(), StringUtils.hasText(reason) ? reason : "手工作废"));
        contractMapper.updateById(logObj);
    }

    @Override
    public EleContractDO getContractForWrite(Long id) {
        EleContractDO contract = id == null ? null : contractMapper.selectById(id);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        try {
            // 与查询侧的收束口径一致：本部门 + 所有下级；超管放行
            DeptScopeUtils.assertSameDept(contract.getDeptId());
        } catch (IllegalArgumentException e) {
            // DeptScopeUtils 抛的是 IllegalArgumentException（它不依赖本模块的错误码），
            // 这里转成合同域的错误码，前端才能按业务错误提示而不是「系统异常」
            throw exception(CONTRACT_DEPT_FORBIDDEN);
        }
        return contract;
    }

    @Override
    public ContractPaymentRespVO getPaymentSummary(Long id) {
        EleContractDO contract = getContractForWrite(id);
        BigDecimal received = voucherMapper.selectReceivedAmountByContractId(
                TenantContextHolder.getRequiredTenantId(), contract.getId());
        BigDecimal receivedAmount = received == null ? BigDecimal.ZERO : received;
        BigDecimal contractAmount = contract.getContractAmount();

        ContractPaymentRespVO resp = new ContractPaymentRespVO();
        resp.setContractId(contract.getId());
        resp.setContractNo(contract.getContractNo());
        resp.setContractAmount(contractAmount);
        resp.setReceivedAmount(receivedAmount);
        // 合同金额缺失时返回 null，而不是 0 - 已收 的假负数
        resp.setUnreceivedAmount(contractAmount == null ? null : contractAmount.subtract(receivedAmount));
        return resp;
    }

    // ==================== 私有 ====================

    /** 归属部门：前端没传就用登录人部门；都没有记 0（未分配），与其它域一致 */
    private Long resolveDeptId(Long provided) {
        if (provided != null) {
            return provided;
        }
        Long deptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (deptId == null) {
            log.warn("[resolveDeptId][当前账号未分配部门，合同归属记为 0] userId={}",
                    SecurityFrameworkUtils.getLoginUserId());
            return 0L;
        }
        return deptId;
    }

    /** HT + yyyyMMdd + 4 位当日序号；取「已用的最大号 + 1」而不是数行数 */
    private String generateContractNo() {
        String prefix = NO_PREFIX + LocalDate.now().format(DATE_FMT);
        EleContractDO last = contractMapper.selectLastByNoPrefix(prefix);
        long seq = 1L;
        if (last != null && last.getContractNo() != null) {
            String tail = last.getContractNo().substring(prefix.length());
            try {
                seq = Long.parseLong(tail) + 1;
            } catch (NumberFormatException e) {
                log.warn("[generateContractNo][历史单号 {} 尾段不是数字，从 1 重新计]", last.getContractNo());
            }
        }
        if (seq > MAX_SEQ) {
            throw exception(CONTRACT_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    private String toJson(Map<String, Object> values) {
        return values == null ? "{}" : JsonUtils.toJsonString(values);
    }

    /**
     * 合同金额快照：取关联方案的折后总额
     *
     * 方案不存在时直接报错，而不是落一个 null 金额 —— 否则这份合同永远对不出「还差多少」。
     */
    private BigDecimal resolveContractAmount(Long planId) {
        if (planId == null) {
            return null;
        }
        PlanDO plan = planMapper.selectById(planId);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        return plan.getFinalAmount();
    }

    /** DO 列表 → VO 列表，一次性把模板 / 客户 / 项目名称补齐（不做 N+1 查询） */
    private List<EleContractRespVO> buildRespList(List<EleContractDO> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, String> templateNames = nameMap(list.stream().map(EleContractDO::getTemplateId).toList(),
                ids -> templateMapper.selectByIds(ids).stream()
                        .collect(Collectors.toMap(EleContractTemplateDO::getId, EleContractTemplateDO::getName)));
        Map<Long, String> customerNames = nameMap(list.stream().map(EleContractDO::getCustomerId).toList(),
                ids -> customerMapper.selectByIds(ids).stream()
                        .collect(Collectors.toMap(CustomerDO::getId, CustomerDO::getName)));
        Map<Long, String> projectNames = nameMap(list.stream().map(EleContractDO::getProjectId).toList(),
                ids -> projectMapper.selectByIds(ids).stream()
                        .collect(Collectors.toMap(ProjectDO::getId, ProjectDO::getName)));

        return list.stream().map(contract -> {
            EleContractRespVO vo = new EleContractRespVO();
            vo.setId(contract.getId());
            vo.setContractNo(contract.getContractNo());
            vo.setTemplateId(contract.getTemplateId());
            vo.setTemplateName(templateNames.get(contract.getTemplateId()));
            vo.setTitle(contract.getTitle());
            vo.setCustomerId(contract.getCustomerId());
            vo.setCustomerName(customerNames.get(contract.getCustomerId()));
            vo.setProjectId(contract.getProjectId());
            vo.setProjectName(projectNames.get(contract.getProjectId()));
            vo.setPlanId(contract.getPlanId());
            vo.setContractAmount(contract.getContractAmount());
            vo.setStatus(contract.getStatus());
            vo.setStatusLabel(ContractStatusEnum.labelOf(contract.getStatus()));
            vo.setFieldValues(parseValues(contract.getFieldValuesJson()));
            vo.setPdfUrl(contract.getPdfUrl());
            vo.setSignedPdfUrl(contract.getSignedPdfUrl());
            vo.setContentHash(contract.getContentHash());
            vo.setPrevHash(contract.getPrevHash());
            vo.setSealId(contract.getSealId());
            vo.setSignUserId(contract.getSignUserId());
            vo.setSignTime(contract.getSignTime());
            vo.setSignLog(contract.getSignLogJson());
            vo.setDeptId(contract.getDeptId());
            vo.setCreateTime(contract.getCreateTime());
            return vo;
        }).toList();
    }

    /** 批量取名字：先滤掉 null 再一次性查，避免 selectByIds 里出现 null 主键 */
    private Map<Long, String> nameMap(List<Long> ids, Function<Collection<Long>, Map<Long, String>> loader) {
        Set<Long> distinct = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) {
            /*
             * 必须返回可变 HashMap，不能用 Map.of()。
             *
             * 调用方写的是 `map.get(contract.getProjectId())`，而 projectId 对草稿合同
             * 就是 null —— 不可变集合的 get(null) 直接抛 NPE，表现为「合同列表/详情 500」。
             * 也就是说只要有任意一份合同没关联项目，整个合同页就打不开（实测复现）。
             *
             * 同一个坑在 ProjectController.loadCustomerNames 也出现过一次：
             * 凡是「id → name 映射 + 外键可能为 null」的地方，都不能用 Map.of()。
             */
            return new HashMap<>();
        }
        try {
            Map<Long, String> loaded = loader.apply(distinct);
            return loaded == null ? new HashMap<>() : loaded;
        } catch (Exception e) {
            // 名称只是展示字段，查不到不该让整个列表 500（客户可能已被删）
            log.warn("[nameMap][批量取名失败，列表按空名返回] ids={}", distinct, e);
            return new HashMap<>();
        }
    }

    private Map<String, Object> parseValues(String json) {
        if (!StringUtils.hasText(json)) {
            return Map.of();
        }
        try {
            Map<String, Object> values = JsonUtils.parseMap(json);
            return values == null ? Map.of() : values;
        } catch (Exception e) {
            log.warn("[parseValues][合同字段值解析失败] json={}", json, e);
            return Map.of();
        }
    }

}
