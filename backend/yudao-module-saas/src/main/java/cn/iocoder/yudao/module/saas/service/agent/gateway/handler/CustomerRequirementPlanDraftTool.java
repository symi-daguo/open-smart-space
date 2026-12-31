/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementPlanDraftRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** customer.requirement.planDraft —— 由已确认需求确认单幂等生成/复用方案草稿（写，中风险）。 */
@Component
public class CustomerRequirementPlanDraftTool implements AgentToolHandler {

    @Resource private ReceptionService receptionService;

    @Override
    public String toolName() {
        return "customer.requirement.planDraft";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long requirementId = ctx.requireLong(params, "requirementId");
        Boolean force = ctx.optBool(params, "force");
        boolean forceFlag = Boolean.TRUE.equals(force);
        RequirementPlanDraftRespVO resp = receptionService.generatePlanDraft(requirementId, forceFlag);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("planId", resp.getPlanId());
        data.put("planNo", resp.getPlanNo());
        data.put("planName", resp.getPlanName());
        data.put("reused", resp.getReused());
        data.put("planStatus", resp.getPlanStatus());
        data.put("requirementId", resp.getRequirementId());
        data.put("receptionId", resp.getReceptionId());
        data.put("customerId", resp.getCustomerId());
        data.put("receptionStatus", resp.getReceptionStatus());
        data.put("receptionStatusLabel", resp.getReceptionStatusLabel());
        data.put("designerUrl", "/plan/designer?id=" + resp.getPlanId());
        String paramsText = "customer.requirement.planDraft|requirement=" + requirementId
                + "|force=" + forceFlag + "|plan=" + resp.getPlanId() + "|reused=" + resp.getReused();
        return AgentToolResult.ofWrite(data, resp.getPlanId(), paramsText);
    }
}