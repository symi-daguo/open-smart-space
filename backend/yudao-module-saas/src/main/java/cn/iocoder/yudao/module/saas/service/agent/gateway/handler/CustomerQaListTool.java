/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchivePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.QaArchiveService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * customer.qa.list —— 查询客户/项目问答归档（只读，低风险）
 */
@Component
public class CustomerQaListTool implements AgentToolHandler {

    @Resource
    private QaArchiveService qaArchiveService;

    @Override
    public String toolName() {
        return "customer.qa.list";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long customerId = ctx.optLong(params, "customerId");
        Long projectId = ctx.optLong(params, "projectId");
        Long receptionId = ctx.optLong(params, "receptionId");
        if (customerId == null && projectId == null && receptionId == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                    .exception(cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID,
                            "customerId/projectId/receptionId", "至少填一个查询条件");
        }
        QaArchivePageReqVO reqVO = new QaArchivePageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setCustomerId(customerId);
        reqVO.setProjectId(projectId);
        reqVO.setReceptionId(receptionId);
        reqVO.setSource(ctx.optString(params, "source"));
        reqVO.setKeyword(ctx.optString(params, "keyword"));
        var page = qaArchiveService.page(reqVO);
        List<Map<String, Object>> list = new ArrayList<>();
        for (QaArchiveRespVO a : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("archiveId", a.getId());
            row.put("customerId", a.getCustomerId());
            row.put("customerName", a.getCustomerName());
            row.put("projectId", a.getProjectId());
            row.put("projectName", a.getProjectName());
            row.put("receptionId", a.getReceptionId());
            row.put("source", a.getSource());
            row.put("sourceLabel", a.getSourceLabel());
            row.put("question", a.getQuestion());
            row.put("answer", a.getAnswer());
            row.put("refs", a.getRefs());
            row.put("createTime", a.getCreateTime());
            list.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);
        String paramsText = "customer.qa.list|customer=" + customerId + "|project=" + projectId
                + "|reception=" + receptionId + "|source=" + reqVO.getSource();
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
