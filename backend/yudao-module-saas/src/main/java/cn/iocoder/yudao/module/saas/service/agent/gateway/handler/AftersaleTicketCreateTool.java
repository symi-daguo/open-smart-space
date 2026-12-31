/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** aftersale.ticket.create —— 新建售后工单（写，中风险） */
@Component
public class AftersaleTicketCreateTool implements AgentToolHandler {
    @Resource private AftersaleService aftersaleService;

    @Override public String toolName() { return "aftersale.ticket.create"; }

    @Override public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        AftersaleSaveReqVO req = new AftersaleSaveReqVO();
        req.setCustomerId(ctx.requireLong(params, "customerId"));
        req.setTypeId(ctx.requireLong(params, "typeId"));
        req.setProblemDesc(ctx.requireString(params, "problemDesc"));
        req.setProjectId(ctx.optLong(params, "projectId"));
        req.setContactName(ctx.optString(params, "contactName"));
        req.setContactPhone(ctx.optString(params, "contactPhone"));
        req.setAddress(ctx.optString(params, "address"));
        req.setUrgency(ctx.optInt(params, "urgency"));
        req.setRemark(ctx.optString(params, "remark"));
        Long id = aftersaleService.createAftersale(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ticketId", id);
        data.put("customerId", req.getCustomerId());
        data.put("problemDesc", req.getProblemDesc());
        return AgentToolResult.ofWrite(data, id, "aftersale.ticket.create|customer=" + req.getCustomerId());
    }
}
