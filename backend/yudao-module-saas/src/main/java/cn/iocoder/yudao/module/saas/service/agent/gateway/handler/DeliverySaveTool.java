/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.delivery.vo.DeliveryCheckSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.delivery.DeliveryService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** project.delivery.save —— 新建/更新交付清单（写，中风险） */
@Component
public class DeliverySaveTool implements AgentToolHandler {
    @Resource private DeliveryService deliveryService;

    @Override public String toolName() { return "project.delivery.save"; }

    @Override public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        DeliveryCheckSaveReqVO req = new DeliveryCheckSaveReqVO();
        req.setId(ctx.optLong(params, "id"));
        req.setProjectId(ctx.optLong(params, "projectId"));
        req.setProjectName(ctx.optString(params, "projectName"));
        req.setPhase(ctx.optInt(params, "phase"));
        req.setTitle(ctx.requireString(params, "title"));
        req.setResult(ctx.optString(params, "result"));
        req.setFileUrls(ctx.optString(params, "fileUrls"));
        req.setRemark(ctx.optString(params, "remark"));
        req.setDeptId(ctx.optLong(params, "deptId"));
        Long id = deliveryService.save(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deliveryId", id);
        data.put("title", req.getTitle());
        data.put("phase", req.getPhase());
        return AgentToolResult.ofWrite(data, id, "project.delivery.save|title=" + req.getTitle());
    }
}
