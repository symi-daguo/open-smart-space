/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptStatsRespVO;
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
 * plan.share.receipt.stats —— 方案确认率与回执统计（只读，低风险）
 *
 * <p><b>口径</b>（对应《开源配套项目迭代建议与 Agent 学习手册》成交账 C3）：
 * <ul>
 *   <li>方案确认率 = 已收到「确认方案」回执的方案数 ÷ 已发出有效分享链接的方案数 × 100%（1 位小数）</li>
 *   <li>有效分享链接 = 未撤销且未过期；确认类指标只认有效链接上的确认回执</li>
 *   <li>回执总数 / 待处理 / 分类计数取全部回执（含已撤销链接上的历史回执，方便复盘）</li>
 * </ul>
 *
 * <p>传 {@code planId} 看单个方案；不传则按当前账号的数据范围统计全店（与方案列表同一套部门口径）。
 */
@Component
public class PlanShareReceiptStatsTool implements AgentToolHandler {

    @Resource
    private PlanShareReceiptService planShareReceiptService;

    @Override
    public String toolName() {
        return "plan.share.receipt.stats";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long planId = ctx.optLong(params, "planId");
        PlanShareReceiptStatsRespVO st = planShareReceiptService.stats(planId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("planId", st.getPlanId());
        data.put("planTotal", st.getPlanTotal());
        data.put("sharedPlanTotal", st.getSharedPlanTotal());
        data.put("confirmedPlanTotal", st.getConfirmedPlanTotal());
        data.put("confirmRate", st.getConfirmRate());
        data.put("shareTotal", st.getShareTotal());
        data.put("confirmedShareTotal", st.getConfirmedShareTotal());
        data.put("viewTotal", st.getViewTotal());
        data.put("receiptTotal", st.getReceiptTotal());
        data.put("pendingReceiptTotal", st.getPendingReceiptTotal());
        List<Map<String, Object>> byType = new ArrayList<>();
        if (st.getByType() != null) {
            for (PlanShareReceiptStatsRespVO.TypeCount tc : st.getByType()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("receiptType", tc.getReceiptType());
                row.put("typeName", tc.getTypeName());
                row.put("count", tc.getCount());
                byType.add(row);
            }
        }
        data.put("byType", byType);

        String paramsText = "plan.share.receipt.stats|planId=" + planId;
        return AgentToolResult.ofQuery(data, paramsText);
    }
}