/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.TranscriptRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** customer.reception.query —— 查询接待登记（只读，低风险），不返回备注自由文本。 */
@Component
public class CustomerReceptionQueryTool implements AgentToolHandler {

    @Resource private ReceptionService receptionService;

    @Override public String toolName() { return "customer.reception.query"; }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ReceptionPageReqVO reqVO = new ReceptionPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setKeyword(ctx.optString(params, "keyword"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setSource(ctx.optString(params, "source"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setProjectId(ctx.optLong(params, "projectId"));
        reqVO.setOwnerUserId(ctx.optLong(params, "ownerUserId"));
        reqVO.setDeptId(ctx.optLong(params, "deptId"));

        boolean includeTranscripts = Boolean.TRUE.equals(ctx.optBool(params, "includeTranscripts"));
        PageResult<ReceptionRespVO> page = receptionService.getReceptionPage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (ReceptionRespVO r : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("receptionId", r.getId());
            row.put("receptionNo", r.getReceptionNo());
            row.put("customerId", r.getCustomerId());
            row.put("projectId", r.getProjectId());
            row.put("projectName", r.getProjectName());
            row.put("customerName", r.getCustomerName());
            row.put("mobile", r.getMobile());
            row.put("source", r.getSource());
            row.put("status", r.getStatus());
            row.put("statusLabel", r.getStatusLabel());
            row.put("budgetMin", r.getBudgetMin());
            row.put("budgetMax", r.getBudgetMax());
            row.put("houseType", r.getHouseType());
            row.put("areaSqm", r.getAreaSqm());
            row.put("decisionMaker", r.getDecisionMaker());
            row.put("demand", r.getDemand());
            row.put("priority", r.getPriority());
            row.put("ownerUserId", r.getOwnerUserId());
            row.put("deptId", r.getDeptId());
            row.put("nextAction", r.getNextAction());
            row.put("createTime", r.getCreateTime());
            row.put("transcriptCount", r.getTranscriptCount());
            if (r.getRequirement() != null) {
                row.put("requirementStatus", r.getRequirement().getConfirmStatus());
                row.put("requirementStatusLabel", r.getRequirement().getConfirmStatusLabel());
            }
            if (includeTranscripts) {
                List<Map<String, Object>> transcripts = new ArrayList<>();
                for (TranscriptRespVO t : receptionService.getTranscripts(r.getId())) {
                    Map<String, Object> tm = new LinkedHashMap<>();
                    tm.put("transcriptId", t.getId());
                    tm.put("audioName", t.getAudioName());
                    tm.put("provider", t.getProvider());
                    tm.put("status", t.getStatus());
                    tm.put("statusLabel", t.getStatusLabel());
                    tm.put("transcript", t.getTranscript());
                    tm.put("editedTranscript", t.getEditedTranscript());
                    tm.put("summary", t.getSummary());
                    tm.put("createTime", t.getCreateTime());
                    transcripts.add(tm);
                }
                row.put("transcripts", transcripts);
            }
            list.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);
        String paramsText = "customer.reception.query|keyword=" + reqVO.getKeyword() + "|status=" + reqVO.getStatus()
                + "|customer=" + reqVO.getCustomerId() + "|project=" + reqVO.getProjectId()
                + "|includeTranscripts=" + includeTranscripts;
        return AgentToolResult.ofQuery(data, paramsText);
    }
}