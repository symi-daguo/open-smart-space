/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.CustomerService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID;

/**
 * customer.update —— 修改客户档案（写，中风险）
 *
 * <p><b>风险为什么是 medium 而不是 high</b>
 * 只改已有客户的字段，不新增客户、不涉及金额、随时能再改回来；
 * 与 finance.voucher（错账不可删）不是一个量级。
 *
 * <p><b>归属校验靠 Service，不在这里重写</b>
 * {@code CustomerServiceImpl.updateCustomer} 开头就 {@code assertCustomerDept(existing.getDeptId())}，
 * 跨门店的客户一律拒绝。所以本条工具**没有引入新的越权面**。
 *
 * <p><b>deptId 不传时的处理</b>
 * 业务上 deptId 是必填（CUSTOMER_DEPT_REQUIRED），但「改个跟进阶段」时让模型先查门店
 * 纯属多余，所以不传就沿用该客户当前门店 —— 归属不变，不构成「把客户搬到别的门店」。
 * 传了就照传，Service 的跨门店校验照样会拦。
 */
@Component
public class CustomerUpdateTool implements AgentToolHandler {

    @Resource
    private CustomerService customerService;

    @Override
    public String toolName() {
        return "customer.update";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        CustomerSaveReqVO reqVO = new CustomerSaveReqVO();
        reqVO.setId(ctx.requireLong(params, "id"));

        Long deptId = ctx.optLong(params, "deptId");
        if (deptId == null) {
            CustomerDO existing = customerService.getCustomer(reqVO.getId());
            deptId = existing == null ? null : existing.getDeptId();
        }
        reqVO.setDeptId(deptId);

        reqVO.setName(ctx.optString(params, "name"));
        reqVO.setOwnerId(ctx.optLong(params, "ownerId"));
        reqVO.setPhone(ctx.optString(params, "phone"));
        reqVO.setCompanyName(ctx.optString(params, "companyName"));
        reqVO.setProjectName(ctx.optString(params, "projectName"));
        reqVO.setRegionCode(ctx.optString(params, "regionCode"));
        reqVO.setAddress(ctx.optString(params, "address"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setLevel(ctx.optInt(params, "level"));
        reqVO.setAreaSize(ctx.optDecimal(params, "areaSize"));
        reqVO.setHouseType(ctx.optString(params, "houseType"));
        reqVO.setChannelId(ctx.optLong(params, "channelId"));
        reqVO.setSourceId(ctx.optLong(params, "sourceId"));
        reqVO.setPriceLevelId(ctx.optLong(params, "priceLevelId"));
        // stage 是中文枚举字符串（待量房/已量房/…），不是数字，别改成 optInt
        reqVO.setStage(ctx.optString(params, "stage"));
        reqVO.setDemand(ctx.optString(params, "demand"));
        reqVO.setRemark(ctx.optString(params, "remark"));
        reqVO.setNextFollowTime(parseTime(ctx.optString(params, "nextFollowTime")));

        customerService.updateCustomer(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customerId", reqVO.getId());
        data.put("deptId", reqVO.getDeptId());
        data.put("changedFields", changedFields(reqVO));

        /*
         * 摘要只写「改了哪些字段」，不写字段值：
         * 电话、地址、客户需求都属于个人信息，会永久留在 agent_audit 里，
         * 写进去等于给敏感信息又开了一个副本。字段名足够复盘。
         */
        String paramsText = "customer.update|id=" + reqVO.getId()
                + "|dept=" + reqVO.getDeptId()
                + "|fields=" + String.join(",", changedFields(reqVO));
        return AgentToolResult.ofWrite(data, reqVO.getId(), paramsText);
    }

    private static LocalDateTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim().replace(' ', 'T'));
        } catch (Exception e) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, "nextFollowTime",
                    "格式应为 yyyy-MM-dd HH:mm:ss，实际是「" + text + "」");
        }
    }

    /** 本次实际改动的字段名（用于回显与审计摘要） */
    private static List<String> changedFields(CustomerSaveReqVO reqVO) {
        List<String> fields = new ArrayList<>();
        addIfPresent(fields, "name", reqVO.getName());
        addIfPresent(fields, "ownerId", reqVO.getOwnerId());
        addIfPresent(fields, "phone", reqVO.getPhone());
        addIfPresent(fields, "companyName", reqVO.getCompanyName());
        addIfPresent(fields, "projectName", reqVO.getProjectName());
        addIfPresent(fields, "regionCode", reqVO.getRegionCode());
        addIfPresent(fields, "address", reqVO.getAddress());
        addIfPresent(fields, "status", reqVO.getStatus());
        addIfPresent(fields, "level", reqVO.getLevel());
        addIfPresent(fields, "areaSize", reqVO.getAreaSize());
        addIfPresent(fields, "houseType", reqVO.getHouseType());
        addIfPresent(fields, "channelId", reqVO.getChannelId());
        addIfPresent(fields, "sourceId", reqVO.getSourceId());
        addIfPresent(fields, "priceLevelId", reqVO.getPriceLevelId());
        addIfPresent(fields, "stage", reqVO.getStage());
        addIfPresent(fields, "demand", reqVO.getDemand());
        addIfPresent(fields, "remark", reqVO.getRemark());
        addIfPresent(fields, "nextFollowTime", reqVO.getNextFollowTime());
        return fields;
    }

    private static void addIfPresent(List<String> fields, String name, Object value) {
        if (value != null) {
            fields.add(name);
        }
    }
}
