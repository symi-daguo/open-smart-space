/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareReceiptService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * plan.share.receipt.list —— 查询分享页客户回执（只读，低风险）
 *
 * <p><b>为什么需要这个工具</b>：《开源配套项目迭代建议与 Agent 学习手册》P08 / P09 的链路是
 * 「客户点开 / 确认 → 回执自动进企业工作台任务与复盘」—— 企业工作台 / Hermes
 * 走 MCP 来取回执时，这条工具就是数据出口。没有它，回执只能人肉打开后台看。
 *
 * <p><b>为什么联系电话要脱敏</b>：机器人只需要知道「哪条回执要跟进、客户说了什么」，
 * 不需要完整手机号；要打电话回访的销售在后台「分享给客户」弹窗里看完整号码。
 * 与 aftersale.ticket.query 的脱敏口径一致。
 *
 * <p><b>数据范围</b>：复用 {@link PlanShareReceiptService#listRecent} 里的部门归属校验
 * （{@code DeptScopeUtils.assertSameDept}），与后台页面同一套口径，不在工具里另写一份。
 */
@Component
public class PlanShareReceiptListTool implements AgentToolHandler {

    @Resource
    private PlanShareReceiptService planShareReceiptService;

    @Override
    public String toolName() {
        return "plan.share.receipt.list";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long planId = ctx.optLong(params, "planId");
        Integer status = ctx.optInt(params, "status");
        Integer receiptType = ctx.optInt(params, "receiptType");
        Integer limit = ctx.optInt(params, "limit");

        List<PlanShareReceiptRespVO> rows = planShareReceiptService.listRecent(planId, status, receiptType, limit);
        List<Map<String, Object>> list = new ArrayList<>(rows.size());
        for (PlanShareReceiptRespVO r : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("receiptId", r.getId());
            row.put("planId", r.getPlanId());
            row.put("shareId", r.getShareId());
            row.put("receiptType", r.getReceiptType());
            row.put("receiptTypeName", r.getReceiptTypeName());
            row.put("content", StrUtil.maxLength(r.getContent(), 200));
            row.put("contactName", r.getContactName());
            row.put("contactPhone", maskPhone(r.getContactPhone()));
            row.put("status", r.getStatus());
            row.put("handleRemark", r.getHandleRemark());
            row.put("handleTime", r.getHandleTime());
            row.put("createTime", r.getCreateTime());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", list.size());
        data.put("list", list);

        String paramsText = "plan.share.receipt.list|planId=" + planId
                + "|status=" + status
                + "|receiptType=" + receiptType
                + "|limit=" + (limit == null ? 20 : limit);
        return AgentToolResult.ofQuery(data, paramsText);
    }

    /** 联系电话脱敏：只留前 3 位与后 4 位（短号 / 座机同样不返回完整号码） */
    static String maskPhone(String phone) {
        if (StrUtil.isBlank(phone)) {
            return phone;
        }
        String p = phone.trim();
        if (p.length() >= 8) {
            return p.substring(0, 3) + "****" + p.substring(p.length() - 4);
        }
        if (p.length() > 2) {
            return p.substring(0, 2) + "****";
        }
        return "****";
    }
}