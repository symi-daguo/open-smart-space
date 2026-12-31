/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** customer.requirement.save —— 保存或确认需求确认单（写，中风险）。 */
@Component
public class CustomerRequirementSaveTool implements AgentToolHandler {

    @Resource private ReceptionService receptionService;

    @Override public String toolName() { return "customer.requirement.save"; }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        RequirementSaveReqVO reqVO = new RequirementSaveReqVO();
        reqVO.setReceptionId(ctx.requireLong(params, "receptionId"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setBudgetMin(ctx.optDecimal(params, "budgetMin"));
        reqVO.setBudgetMax(ctx.optDecimal(params, "budgetMax"));
        reqVO.setHouseType(ctx.optString(params, "houseType"));
        reqVO.setRooms(ctx.optString(params, "rooms"));
        reqVO.setAreaSqm(ctx.optDecimal(params, "areaSqm"));
        reqVO.setStylePref(ctx.optString(params, "stylePref"));
        reqVO.setSmartFocus(ctx.optString(params, "smartFocus"));
        reqVO.setPainPoints(ctx.optString(params, "painPoints"));
        reqVO.setDecisionMaker(ctx.optString(params, "decisionMaker"));
        reqVO.setDecisionRole(ctx.optString(params, "decisionRole"));
        reqVO.setTimeline(ctx.optString(params, "timeline"));
        reqVO.setMustHave(ctx.optString(params, "mustHave"));
        reqVO.setExcludeItems(ctx.optString(params, "excludeItems"));
        Integer confirmStatus = ctx.optInt(params, "confirmStatus");
        reqVO.setConfirmStatus(confirmStatus == null ? 0 : confirmStatus);
        reqVO.setRemark(ctx.optString(params, "remark"));

        RequirementRespVO saved = receptionService.saveRequirement(reqVO);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("requirementId", saved.getId());
        data.put("receptionId", saved.getReceptionId());
        data.put("confirmStatus", saved.getConfirmStatus());
        data.put("confirmStatusLabel", saved.getConfirmStatusLabel());
        data.put("confirmedTime", saved.getConfirmedTime());
        String paramsText = "customer.requirement.save|reception=" + reqVO.getReceptionId()
                + "|confirmStatus=" + saved.getConfirmStatus() + "|houseType=" + reqVO.getHouseType();
        return AgentToolResult.ofWrite(data, saved.getId(), paramsText);
    }
}