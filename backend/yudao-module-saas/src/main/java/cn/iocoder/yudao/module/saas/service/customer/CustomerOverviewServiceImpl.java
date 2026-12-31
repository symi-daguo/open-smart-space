/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.hutool.core.util.DesensitizedUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerOverviewRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleServiceImpl;
import cn.iocoder.yudao.module.saas.service.plan.PlanConvertRules;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.CUSTOMER_NOT_EXISTS;

/**
 * 客户全景实现：5 张表各查一次，内存里拼起来。
 *
 * <p>为什么不在 SQL 里做多表 JOIN / 子查询：五张表都在不同域、各自带 tenant_id 与 deleted 口径，
 * 交给 MyBatis-Plus 的租户拦截器逐表查最不容易漏；客户维度数据量天然小（一个客户几十条以内），
 * 不存在 N+1（是固定的 5 次查询，不随客户数增长）。每类记录最多回前端 8 条（设备 20 条），
 * 避免一个跟了三年的老客户把全量工单都塞进抽屉。
 */
@Service
@Slf4j
public class CustomerOverviewServiceImpl implements CustomerOverviewService {

    /** 每类关联记录回传给前端的最大条数 */
    private static final int RECENT_LIMIT = 8;
    private static final int DEVICE_LIMIT = 20;

    private static final Map<Integer, String> PROJECT_STATUS_LABELS = Map.of(
            1, "待开工", 2, "施工中", 3, "已完成", 4, "已作废");

    /** 在建口径：待开工 + 施工中 */
    private static final List<Integer> ONGOING_PROJECT_STATUS = List.of(1, 2);

    /** 未完结售后口径：待派单 / 待接收 / 服务中 */
    private static final List<Integer> OPEN_AFTERSALE_STATUS = List.of(
            AftersaleServiceImpl.STATUS_PENDING_ASSIGN,
            AftersaleServiceImpl.STATUS_PENDING_ACCEPT,
            AftersaleServiceImpl.STATUS_IN_SERVICE);

    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private EleContractMapper contractMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private AftersaleMapper aftersaleMapper;
    @Resource
    private DeviceMapper deviceMapper;

    @Override
    public CustomerOverviewRespVO getCustomerOverview(Long customerId) {
        CustomerDO customer = customerId == null ? null : customerMapper.selectById(customerId);
        if (customer == null) {
            throw exception(CUSTOMER_NOT_EXISTS);
        }
        // 数据范围与客户列表同一口径：不在本部门（含下级）范围内按不存在返回，不泄露别家客户
        try {
            DeptScopeUtils.assertSameDept(customer.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(CUSTOMER_NOT_EXISTS);
        }

        CustomerOverviewRespVO vo = new CustomerOverviewRespVO();
        vo.setId(customer.getId());
        vo.setCustomerNo(customer.getCustomerNo());
        vo.setName(customer.getName());
        vo.setPhone(DesensitizedUtil.mobilePhone(customer.getPhone()));
        vo.setProjectName(customer.getProjectName());
        vo.setAddress(customer.getAddress());
        vo.setStatus(customer.getStatus());
        vo.setLevel(customer.getLevel());
        vo.setStage(customer.getStage());

        fillPlans(vo, customer.getId());
        fillContracts(vo, customer.getId());
        List<ProjectDO> projects = fillProjects(vo, customer.getId());
        fillAftersales(vo, customer.getId());
        fillDevices(vo, projects);
        return vo;
    }

    // ==================== 方案 ====================

    private void fillPlans(CustomerOverviewRespVO vo, Long customerId) {
        List<PlanDO> plans = planMapper.selectList(new LambdaQueryWrapperX<PlanDO>()
                .eq(PlanDO::getCustomerId, customerId)
                .orderByDesc(PlanDO::getId));
        vo.setPlanCount(plans.size());
        List<CustomerOverviewRespVO.Item> items = new ArrayList<>();
        for (PlanDO plan : plans) {
            if (items.size() >= RECENT_LIMIT) {
                break;
            }
            CustomerOverviewRespVO.Item item = new CustomerOverviewRespVO.Item();
            item.setId(plan.getId());
            item.setNo(plan.getPlanNo());
            item.setTitle(plan.getName());
            item.setStatus(plan.getStatus());
            item.setStatusLabel(PlanConvertRules.statusLabel(plan.getStatus()));
            item.setAmount(plan.getFinalAmount() != null ? plan.getFinalAmount() : plan.getTotalAmount());
            item.setExtra(plan.getProjectName());
            item.setTime(plan.getCreateTime());
            items.add(item);
        }
        vo.setPlans(items);
    }

    // ==================== 合同 ====================

    private void fillContracts(CustomerOverviewRespVO vo, Long customerId) {
        List<EleContractDO> contracts = contractMapper.selectList(new LambdaQueryWrapperX<EleContractDO>()
                .eq(EleContractDO::getCustomerId, customerId)
                .orderByDesc(EleContractDO::getId));
        vo.setContractCount(contracts.size());

        int signedCount = 0;
        BigDecimal signedAmount = BigDecimal.ZERO;
        List<CustomerOverviewRespVO.Item> items = new ArrayList<>();
        for (EleContractDO contract : contracts) {
            boolean signed = Objects.equals(contract.getStatus(), ContractStatusEnum.SIGNED.getStatus());
            if (signed) {
                signedCount++;
                if (contract.getContractAmount() != null) {
                    signedAmount = signedAmount.add(contract.getContractAmount());
                }
            }
            if (items.size() >= RECENT_LIMIT) {
                continue;
            }
            CustomerOverviewRespVO.Item item = new CustomerOverviewRespVO.Item();
            item.setId(contract.getId());
            item.setNo(contract.getContractNo());
            item.setTitle(contract.getTitle());
            item.setStatus(contract.getStatus());
            item.setStatusLabel(ContractStatusEnum.labelOf(contract.getStatus()));
            item.setAmount(contract.getContractAmount());
            // 已签的展示签署时间，未签的展示创建时间，列表里时间列才有意义
            item.setTime(signed && contract.getSignTime() != null ? contract.getSignTime() : contract.getCreateTime());
            items.add(item);
        }
        vo.setSignedContractCount(signedCount);
        vo.setSignedContractAmount(signedAmount);
        vo.setContracts(items);
    }

    // ==================== 项目 ====================

    private List<ProjectDO> fillProjects(CustomerOverviewRespVO vo, Long customerId) {
        List<ProjectDO> projects = projectMapper.selectList(new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getCustomerId, customerId)
                .orderByDesc(ProjectDO::getId));
        vo.setProjectCount(projects.size());
        int ongoing = (int) projects.stream()
                .filter(p -> p.getStatus() != null && ONGOING_PROJECT_STATUS.contains(p.getStatus()))
                .count();
        vo.setOngoingProjectCount(ongoing);

        List<CustomerOverviewRespVO.Item> items = new ArrayList<>();
        for (ProjectDO project : projects) {
            if (items.size() >= RECENT_LIMIT) {
                break;
            }
            CustomerOverviewRespVO.Item item = new CustomerOverviewRespVO.Item();
            item.setId(project.getId());
            item.setNo(project.getProjectNo());
            item.setTitle(project.getName());
            item.setStatus(project.getStatus());
            item.setStatusLabel(project.getStatus() == null ? "未知"
                    : PROJECT_STATUS_LABELS.getOrDefault(project.getStatus(), "未知(" + project.getStatus() + ")"));
            item.setExtra(project.getAddress());
            item.setTime(project.getCreateTime());
            items.add(item);
        }
        vo.setProjects(items);
        return projects;
    }

    // ==================== 售后 ====================

    private void fillAftersales(CustomerOverviewRespVO vo, Long customerId) {
        List<AftersaleDO> tickets = aftersaleMapper.selectList(new LambdaQueryWrapperX<AftersaleDO>()
                .eq(AftersaleDO::getCustomerId, customerId)
                .orderByDesc(AftersaleDO::getId));
        vo.setAftersaleCount(tickets.size());
        int open = (int) tickets.stream()
                .filter(t -> t.getStatus() != null && OPEN_AFTERSALE_STATUS.contains(t.getStatus()))
                .count();
        vo.setOpenAftersaleCount(open);

        List<CustomerOverviewRespVO.Item> items = new ArrayList<>();
        for (AftersaleDO ticket : tickets) {
            if (items.size() >= RECENT_LIMIT) {
                break;
            }
            CustomerOverviewRespVO.Item item = new CustomerOverviewRespVO.Item();
            item.setId(ticket.getId());
            item.setNo(ticket.getTicketNo());
            item.setTitle(ticket.getProblemDesc());
            item.setStatus(ticket.getStatus());
            item.setStatusLabel(AftersaleServiceImpl.statusLabel(ticket.getStatus()));
            item.setExtra(ticket.getUrgency() != null && ticket.getUrgency() == AftersaleServiceImpl.URGENCY_URGENT
                    ? "加急" : null);
            item.setTime(ticket.getCreateTime());
            items.add(item);
        }
        vo.setAftersales(items);
    }

    // ==================== 设备 ====================

    private void fillDevices(CustomerOverviewRespVO vo, List<ProjectDO> projects) {
        List<Long> projectIds = projects.stream().map(ProjectDO::getId).filter(Objects::nonNull).toList();
        if (projectIds.isEmpty()) {
            vo.setDeviceCount(0);
            vo.setOnlineDeviceCount(0);
            vo.setDevices(List.of());
            return;
        }
        List<DeviceDO> devices = deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                .in(DeviceDO::getProjectId, projectIds)
                .orderByDesc(DeviceDO::getId));
        vo.setDeviceCount(devices.size());
        int online = (int) devices.stream()
                .filter(d -> Boolean.TRUE.equals(d.getAvailable()))
                .count();
        vo.setOnlineDeviceCount(online);

        List<CustomerOverviewRespVO.Item> items = new ArrayList<>();
        for (DeviceDO device : devices) {
            if (items.size() >= DEVICE_LIMIT) {
                break;
            }
            CustomerOverviewRespVO.Item item = new CustomerOverviewRespVO.Item();
            item.setId(device.getId());
            item.setNo(device.getEntityId());
            item.setTitle(device.getFriendlyName());
            item.setStatusLabel(device.getAvailable() != null && device.getAvailable() ? "在线" : "离线");
            StringBuilder extra = new StringBuilder();
            if (device.getAreaName() != null && !device.getAreaName().isBlank()) {
                extra.append(device.getAreaName());
            }
            if (device.getState() != null && !device.getState().isBlank()) {
                if (extra.length() > 0) {
                    extra.append(" · ");
                }
                extra.append(device.getState());
            }
            item.setExtra(extra.toString());
            item.setTime(device.getLastChanged());
            items.add(item);
        }
        items.sort(Comparator.comparing(CustomerOverviewRespVO.Item::getTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        vo.setDevices(items);
    }
}