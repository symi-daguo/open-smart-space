/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * project.query —— 查询项目基础资料（只读，低风险）
 *
 * 只返回施工调度需要的字段（编号/名称/状态/地址/工期），
 * 不返回金额、合同号、成本 —— 那些属于财务口径，
 * 机器人要算钱应该走 finance 域并单独授权，不该靠 project.query 顺带拿到。
 */
@Component
public class ProjectQueryTool implements AgentToolHandler {

    @Resource
    private ProjectService projectService;

    @Override
    public String toolName() {
        return "project.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ProjectPageReqVO reqVO = new ProjectPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        // pageSize 是分页大小，按 schema 向模型声明的上限 50 钳位，不能当批量提交条数校验
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setName(ctx.optString(params, "name"));
        reqVO.setProjectNo(ctx.optString(params, "projectNo"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setManagerId(ctx.optLong(params, "managerId"));
        reqVO.setStatus(ctx.optInt(params, "status"));

        PageResult<ProjectDO> page = projectService.getProjectPage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (ProjectDO project : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("projectId", project.getId());
            row.put("projectNo", project.getProjectNo());
            row.put("name", project.getName());
            row.put("status", project.getStatus());
            row.put("address", project.getAddress());
            row.put("startDate", project.getStartDate());
            row.put("planEndDate", project.getPlanEndDate());
            row.put("managerId", project.getManagerId());
            row.put("customerId", project.getCustomerId());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "project.query|name=" + reqVO.getName()
                + "|projectNo=" + reqVO.getProjectNo()
                + "|status=" + reqVO.getStatus()
                + "|customer=" + reqVO.getCustomerId();
        return AgentToolResult.ofQuery(data, paramsText);
    }

}
