/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.commission;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.commission.vo.CommissionRuleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.commission.vo.CommissionSettlementCreateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionRuleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionSettlementDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.mysql.commission.CommissionItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.commission.CommissionRuleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.commission.CommissionSettlementMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

@Service
public class CommissionServiceImpl implements CommissionService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Resource private CommissionRuleMapper ruleMapper;
    @Resource private CommissionSettlementMapper settlementMapper;
    @Resource private CommissionItemMapper itemMapper;
    @Resource private EleContractMapper contractMapper;
    @Resource private CustomerMapper customerMapper;

    @Override
    public List<CommissionRuleDO> listRules(Long deptId) {
        return ruleMapper.selectScopedList(deptId);
    }

    @Override
    public Long saveRule(CommissionRuleSaveReqVO reqVO) {
        if (reqVO.getMinAmount() != null && reqVO.getMaxAmount() != null
                && reqVO.getMinAmount().compareTo(reqVO.getMaxAmount()) > 0) {
            throw exception0(400, "最小合同金额不能大于最大合同金额");
        }
        CommissionRuleDO entity;
        if (reqVO.getId() != null) {
            entity = ruleMapper.selectById(reqVO.getId());
            if (entity == null) {
                throw exception0(404, "提成规则不存在");
            }
            DeptScopeUtils.assertSameDept(entity.getDeptId());
        } else {
            entity = new CommissionRuleDO();
            entity.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        }
        entity.setName(reqVO.getName().trim());
        entity.setBizType(reqVO.getBizType() == null ? 1 : reqVO.getBizType());
        entity.setRate(reqVO.getRate().setScale(2, RoundingMode.HALF_UP));
        entity.setMinAmount(reqVO.getMinAmount());
        entity.setMaxAmount(reqVO.getMaxAmount());
        entity.setStatus(reqVO.getStatus() == null ? 1 : reqVO.getStatus());
        if (reqVO.getDeptId() != null) {
            entity.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        }
        entity.setRemark(reqVO.getRemark());
        if (reqVO.getId() == null) {
            ruleMapper.insert(entity);
        } else {
            ruleMapper.updateById(entity);
        }
        return entity.getId();
    }

    @Override
    public void deleteRule(Long id) {
        CommissionRuleDO rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw exception0(404, "提成规则不存在");
        }
        DeptScopeUtils.assertSameDept(rule.getDeptId());
        ruleMapper.deleteById(id);
    }

    @Override
    public Map<String, Object> preview(Long ruleId, LocalDateTime beginTime, LocalDateTime endTime, Long deptId) {
        CommissionRuleDO rule = requireEnabledRule(ruleId);
        calcPayload payload = calculate(rule, beginTime, endTime, deptId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ruleId", rule.getId());
        result.put("ruleName", rule.getName());
        result.put("rate", rule.getRate());
        result.put("beginTime", beginTime);
        result.put("endTime", endTime);
        result.put("totalBase", payload.totalBase);
        result.put("totalCommission", payload.totalCommission);
        result.put("skippedCount", payload.skippedCount);
        result.put("items", payload.items);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSettlement(CommissionSettlementCreateReqVO reqVO) {
        CommissionRuleDO rule = requireEnabledRule(reqVO.getRuleId());
        calcPayload payload = calculate(rule, reqVO.getBeginTime(), reqVO.getEndTime(), reqVO.getDeptId());
        if (payload.items.isEmpty()) {
            throw exception0(400, "该时间范围内没有可结算的已签合同");
        }
        String batchNo = "CS" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
        CommissionSettlementDO settlement = new CommissionSettlementDO();
        settlement.setBatchNo(batchNo);
        settlement.setRuleId(rule.getId());
        settlement.setRuleName(rule.getName());
        settlement.setPeriodStart(reqVO.getBeginTime());
        settlement.setPeriodEnd(reqVO.getEndTime());
        settlement.setItemCount(payload.items.size());
        settlement.setTotalBase(payload.totalBase);
        settlement.setTotalCommission(payload.totalCommission);
        settlement.setStatus(0);
        settlement.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        settlement.setRemark(reqVO.getRemark());
        settlementMapper.insert(settlement);
        for (CommissionItemDO preview : payload.items) {
            preview.setSettlementId(settlement.getId());
            preview.setDeptId(settlement.getDeptId() != null ? settlement.getDeptId() : preview.getDeptId());
            itemMapper.insert(preview);
        }
        return settlement.getId();
    }

    @Override
    public PageResult<CommissionSettlementDO> pageSettlements(PageParam page, Integer status, String keyword, Long deptId) {
        return settlementMapper.selectScopedPage(page, status, keyword, deptId);
    }

    @Override
    public Map<String, Object> getSettlement(Long id) {
        CommissionSettlementDO settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw exception0(404, "提成结算单不存在");
        }
        DeptScopeUtils.assertSameDept(settlement.getDeptId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("settlement", settlement);
        result.put("items", itemMapper.selectBySettlementId(id));
        return result;
    }

    @Override
    public void confirmSettlement(Long id) {
        CommissionSettlementDO settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw exception0(404, "提成结算单不存在");
        }
        DeptScopeUtils.assertSameDept(settlement.getDeptId());
        if (settlement.getStatus() != null && settlement.getStatus() == 1) {
            throw exception0(400, "该结算单已确认，不能重复确认");
        }
        settlement.setStatus(1);
        settlement.setConfirmedTime(LocalDateTime.now());
        settlement.setConfirmedBy(DeptScopeUtils.currentUserId());
        settlementMapper.updateById(settlement);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSettlement(Long id) {
        CommissionSettlementDO settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw exception0(404, "提成结算单不存在");
        }
        DeptScopeUtils.assertSameDept(settlement.getDeptId());
        if (settlement.getStatus() != null && settlement.getStatus() == 1) {
            throw exception0(400, "已确认的结算单不能删除");
        }
        itemMapper.delete(new LambdaQueryWrapperX<CommissionItemDO>().eq(CommissionItemDO::getSettlementId, id));
        settlementMapper.deleteById(id);
    }

    private CommissionRuleDO requireEnabledRule(Long ruleId) {
        CommissionRuleDO rule = ruleMapper.selectEnabled(ruleId);
        if (rule == null) {
            throw exception0(400, "未找到可用的提成规则，请先创建并启用规则");
        }
        if (rule.getStatus() == null || rule.getStatus() != 1) {
            throw exception0(400, "提成规则已停用，请选择启用中的规则");
        }
        DeptScopeUtils.assertSameDept(rule.getDeptId());
        return rule;
    }

    private calcPayload calculate(CommissionRuleDO rule, LocalDateTime beginTime, LocalDateTime endTime, Long deptId) {
        if (beginTime == null || endTime == null || !endTime.isAfter(beginTime)) {
            throw exception0(400, "结算结束时间必须晚于开始时间");
        }
        LambdaQueryWrapperX<EleContractDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(EleContractDO::getStatus, 3);
        wrapper.ge(EleContractDO::getSignTime, beginTime);
        wrapper.le(EleContractDO::getSignTime, endTime);
        DeptScopeUtils.applyDeptScope(wrapper, EleContractDO::getDeptId, deptId);
        wrapper.orderByDesc(EleContractDO::getSignTime);
        List<EleContractDO> contracts = contractMapper.selectList(wrapper);

        Map<Long, String> customerNames = new HashMap<>();
        calcPayload payload = new calcPayload();
        Set<Long> seenBiz = new HashSet<>();
        for (EleContractDO contract : contracts) {
            if (contract.getId() == null || !seenBiz.add(contract.getId())) {
                continue;
            }
            if (!itemMapper.selectByBiz(1, contract.getId()).isEmpty()) {
                payload.skippedCount++;
                continue;
            }
            BigDecimal base = contract.getContractAmount() == null ? BigDecimal.ZERO : contract.getContractAmount();
            if (base.compareTo(BigDecimal.ZERO) <= 0) {
                payload.skippedCount++;
                continue;
            }
            if (rule.getMinAmount() != null && base.compareTo(rule.getMinAmount()) < 0) {
                payload.skippedCount++;
                continue;
            }
            if (rule.getMaxAmount() != null && base.compareTo(rule.getMaxAmount()) > 0) {
                payload.skippedCount++;
                continue;
            }
            BigDecimal commission = base.multiply(rule.getRate())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            String customerName = "-";
            if (contract.getCustomerId() != null) {
                customerName = customerNames.computeIfAbsent(contract.getCustomerId(), cid -> {
                    CustomerDO customer = customerMapper.selectById(cid);
                    return customer == null || customer.getName() == null ? "-" : customer.getName();
                });
            }
            CommissionItemDO item = new CommissionItemDO();
            item.setBizType(1);
            item.setBizId(contract.getId());
            item.setBizNo(contract.getContractNo());
            item.setCustomerId(contract.getCustomerId());
            item.setCustomerName(customerName);
            item.setBaseAmount(base.setScale(2, RoundingMode.HALF_UP));
            item.setRate(rule.getRate());
            item.setCommissionAmount(commission);
            item.setOwnerUserId(contract.getSignUserId());
            item.setBizTime(contract.getSignTime());
            item.setDeptId(contract.getDeptId());
            item.setRemark(contract.getTitle());
            payload.items.add(item);
            payload.totalBase = payload.totalBase.add(item.getBaseAmount());
            payload.totalCommission = payload.totalCommission.add(commission);
        }
        return payload;
    }

    private static class calcPayload {
        List<CommissionItemDO> items = new ArrayList<>();
        BigDecimal totalBase = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCommission = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int skippedCount;
    }
}
