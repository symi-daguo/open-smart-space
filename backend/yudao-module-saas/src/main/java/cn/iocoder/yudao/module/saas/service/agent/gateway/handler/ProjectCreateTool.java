/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** project.create —— 新建项目并生成施工任务矩阵（写，中风险） */
@Component
public class ProjectCreateTool implements AgentToolHandler {
    @Resource private ProjectService projectService;

    @Override public String toolName() { return "project.create"; }

    @Override public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ProjectSaveReqVO req = new ProjectSaveReqVO();
        req.setDeptId(ctx.requireLong(params, "deptId"));
        req.setName(ctx.requireString(params, "name"));
        req.setCustomerId(ctx.optLong(params, "customerId"));
        req.setPlanId(ctx.optLong(params, "planId"));
        req.setTemplateId(ctx.optLong(params, "templateId"));
        req.setManagerId(ctx.optLong(params, "managerId"));
        req.setAddress(ctx.optString(params, "address"));
        Long id = projectService.createProject(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectId", id);
        data.put("name", req.getName());
        data.put("deptId", req.getDeptId());
        return AgentToolResult.ofWrite(data, id, "project.create|name=" + req.getName() + "|dept=" + req.getDeptId());
    }
}
