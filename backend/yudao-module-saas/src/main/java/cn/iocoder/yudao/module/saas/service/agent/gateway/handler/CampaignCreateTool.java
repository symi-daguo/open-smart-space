/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.campaign.CampaignService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** customer.campaign.create —— 新建获客活动（写，中风险） */
@Component
public class CampaignCreateTool implements AgentToolHandler {
    @Resource private CampaignService campaignService;

    @Override public String toolName() { return "customer.campaign.create"; }

    @Override public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        CampaignSaveReqVO req = new CampaignSaveReqVO();
        req.setName(ctx.requireString(params, "name"));
        req.setChannel(ctx.optString(params, "channel"));
        req.setStatus(ctx.optInt(params, "status"));
        req.setBudget(ctx.optDecimal(params, "budget"));
        req.setLeadCount(ctx.optInt(params, "leadCount"));
        req.setRemark(ctx.optString(params, "remark"));
        req.setDeptId(ctx.optLong(params, "deptId"));
        Long id = campaignService.save(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("campaignId", id);
        data.put("name", req.getName());
        data.put("status", req.getStatus());
        return AgentToolResult.ofWrite(data, id, "customer.campaign.create|name=" + req.getName());
    }
}
