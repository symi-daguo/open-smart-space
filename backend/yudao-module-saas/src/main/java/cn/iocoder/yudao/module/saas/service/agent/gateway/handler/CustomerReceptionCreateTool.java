/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** customer.reception.create —— 新建接待登记（写，中风险）。 */
@Component
public class CustomerReceptionCreateTool implements AgentToolHandler {

    @Resource private ReceptionService receptionService;

    @Override public String toolName() { return "customer.reception.create"; }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ReceptionSaveReqVO reqVO = new ReceptionSaveReqVO();
        reqVO.setCustomerName(ctx.requireString(params, "customerName"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setProjectId(ctx.optLong(params, "projectId"));
        reqVO.setMobile(ctx.optString(params, "mobile"));
        reqVO.setSource(ctx.optString(params, "source"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setBudgetMin(ctx.optDecimal(params, "budgetMin"));
        reqVO.setBudgetMax(ctx.optDecimal(params, "budgetMax"));
        reqVO.setHouseType(ctx.optString(params, "houseType"));
        reqVO.setAreaSqm(ctx.optDecimal(params, "areaSqm"));
        reqVO.setDecisionMaker(ctx.optString(params, "decisionMaker"));
        reqVO.setDemand(ctx.optString(params, "demand"));
        reqVO.setPriority(ctx.optInt(params, "priority"));
        reqVO.setOwnerUserId(ctx.optLong(params, "ownerUserId"));
        reqVO.setDeptId(ctx.optLong(params, "deptId"));
        reqVO.setNextAction(ctx.optString(params, "nextAction"));
        reqVO.setRemark(ctx.optString(params, "remark"));

        Long id = receptionService.createReception(reqVO);
        ReceptionRespVO created = receptionService.getReception(id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("receptionId", id);
        data.put("receptionNo", created.getReceptionNo());
        data.put("customerName", reqVO.getCustomerName());
        data.put("customerId", created.getCustomerId());
        data.put("projectId", created.getProjectId());
        data.put("projectName", created.getProjectName());
        data.put("status", created.getStatus());
        data.put("statusLabel", created.getStatusLabel());
        String paramsText = "customer.reception.create|customerName=" + reqVO.getCustomerName()
                + "|source=" + reqVO.getSource() + "|status=" + reqVO.getStatus();
        return AgentToolResult.ofWrite(data, id, paramsText);
    }
}