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

/** customer.reception.update —— 更新接待状态与跟进信息（写，中风险）。 */
@Component
public class CustomerReceptionUpdateTool implements AgentToolHandler {

    @Resource private ReceptionService receptionService;

    @Override public String toolName() { return "customer.reception.update"; }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long id = ctx.requireLong(params, "receptionId");
        ReceptionRespVO current = receptionService.getReception(id);
        ReceptionSaveReqVO reqVO = new ReceptionSaveReqVO();
        reqVO.setId(id);
        reqVO.setCustomerName(current.getCustomerName());
        reqVO.setCustomerId(params.containsKey("customerId") ? ctx.optLong(params, "customerId") : current.getCustomerId());
        reqVO.setProjectId(params.containsKey("projectId") ? ctx.optLong(params, "projectId") : current.getProjectId());
        reqVO.setMobile(params.containsKey("mobile") ? ctx.optString(params, "mobile") : current.getMobile());
        reqVO.setSource(params.containsKey("source") ? ctx.optString(params, "source") : current.getSource());
        reqVO.setStatus(params.containsKey("status") ? ctx.optInt(params, "status") : current.getStatus());
        reqVO.setBudgetMin(params.containsKey("budgetMin") ? ctx.optDecimal(params, "budgetMin") : current.getBudgetMin());
        reqVO.setBudgetMax(params.containsKey("budgetMax") ? ctx.optDecimal(params, "budgetMax") : current.getBudgetMax());
        reqVO.setHouseType(params.containsKey("houseType") ? ctx.optString(params, "houseType") : current.getHouseType());
        reqVO.setAreaSqm(params.containsKey("areaSqm") ? ctx.optDecimal(params, "areaSqm") : current.getAreaSqm());
        reqVO.setDecisionMaker(params.containsKey("decisionMaker") ? ctx.optString(params, "decisionMaker") : current.getDecisionMaker());
        reqVO.setDemand(params.containsKey("demand") ? ctx.optString(params, "demand") : current.getDemand());
        reqVO.setPriority(params.containsKey("priority") ? ctx.optInt(params, "priority") : current.getPriority());
        reqVO.setOwnerUserId(params.containsKey("ownerUserId") ? ctx.optLong(params, "ownerUserId") : current.getOwnerUserId());
        reqVO.setDeptId(current.getDeptId());
        reqVO.setNextAction(params.containsKey("nextAction") ? ctx.optString(params, "nextAction") : current.getNextAction());
        reqVO.setRemark(current.getRemark());

        receptionService.updateReception(reqVO);
        ReceptionRespVO updated = receptionService.getReception(id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("receptionId", id);
        data.put("receptionNo", updated.getReceptionNo());
        data.put("status", updated.getStatus());
        data.put("statusLabel", updated.getStatusLabel());
        data.put("nextAction", updated.getNextAction());
        data.put("projectId", updated.getProjectId());
        data.put("projectName", updated.getProjectName());
        String paramsText = "customer.reception.update|id=" + id + "|status=" + reqVO.getStatus()
                + "|projectId=" + reqVO.getProjectId()
                + "|nextAction=" + reqVO.getNextAction();
        return AgentToolResult.ofWrite(data, id, paramsText);
    }
}