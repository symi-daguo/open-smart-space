/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCostRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * plan.cost.query —— 单个方案的成本核算（只读，低风险）
 *
 * <p><b>为什么直接复用 PlanService.getPlanCost</b>
 * 成本价是敏感数据，{@code PlanService.applyCostVisibility} 已经按配单配置
 * （{@code show_cost_to_salesman}）做了脱敏。Agent 工具自己再写一套可见性判断，
 * 早晚与后台页面漂移 —— 到时候页面看不到、机器人能查到，就是越权。
 * 所以返回的就是「这个用户本该看到的那一版」。
 *
 * <p><b>为什么成本按当前价重算</b>
 * 不读 plan_main 里落库的 cost_amount：成本价随时会改，落库那个数只适合做列表页粗筛。
 * 这里是给「这单到底赚不赚」用的，必须是当前口径。
 */
@Component
public class PlanCostQueryTool implements AgentToolHandler {

    @Resource
    private PlanService planService;

    @Override
    public String toolName() {
        return "plan.cost.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long planId = ctx.requireLong(params, "planId");

        PlanCostRespVO cost = planService.getPlanCost(planId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("planId", cost.getPlanId());
        data.put("planNo", cost.getPlanNo());
        data.put("planName", cost.getPlanName());
        data.put("customerName", cost.getCustomerName());
        data.put("status", cost.getStatus());
        data.put("totalAmount", cost.getTotalAmount());
        data.put("finalAmount", cost.getFinalAmount());
        data.put("costAmount", cost.getCostAmount());
        data.put("grossProfit", cost.getGrossProfit());
        data.put("grossRate", cost.getGrossRate());
        data.put("staleCount", cost.getStaleCount());

        List<Map<String, Object>> items = new ArrayList<>();
        if (cost.getItems() != null) {
            for (PlanCostRespVO.ItemVO it : cost.getItems()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("productId", it.getProductId());
                row.put("productName", it.getProductName());
                row.put("productModel", it.getProductModel());
                row.put("quantity", it.getQuantity());
                row.put("costPrice", it.getCostPrice());
                row.put("costAmount", it.getCostAmount());
                row.put("finalPrice", it.getFinalPrice());
                row.put("amount", it.getAmount());
                row.put("grossProfit", it.getGrossProfit());
                row.put("grossRate", it.getGrossRate());
                row.put("isGift", it.getIsGift());
                row.put("priceIsStale", it.getPriceIsStale());
                items.add(row);
            }
        }
        data.put("items", items);
        data.put("warnings", cost.getWarnings());

        // 成本/毛利是敏感数，审计摘要里只留方案编号
        String paramsText = "plan.cost.query|planId=" + planId
                + "|planNo=" + cost.getPlanNo();
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
