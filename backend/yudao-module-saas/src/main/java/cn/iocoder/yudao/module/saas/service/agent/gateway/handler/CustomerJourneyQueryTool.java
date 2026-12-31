/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.CustomerJourneyRespVO;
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

/** customer.journey.query —— 查询客户全旅程时间线（只读，低风险）。 */
@Component
public class CustomerJourneyQueryTool implements AgentToolHandler {

    @Resource private ReceptionService receptionService;

    @Override public String toolName() { return "customer.journey.query"; }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long customerId = ctx.requireLong(params, "customerId");
        CustomerJourneyRespVO journey = receptionService.getCustomerJourney(customerId);
        List<Map<String, Object>> items = new ArrayList<>();
        if (journey.getItems() != null) {
            for (CustomerJourneyRespVO.Item i : journey.getItems()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("type", i.getType());
                row.put("typeLabel", i.getTypeLabel());
                row.put("id", i.getId());
                row.put("no", i.getNo());
                row.put("title", i.getTitle());
                row.put("statusLabel", i.getStatusLabel());
                row.put("amount", i.getAmount());
                row.put("extra", i.getExtra());
                row.put("time", i.getTime());
                items.add(row);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customerId", journey.getCustomerId());
        data.put("customerName", journey.getCustomerName());
        data.put("phoneMasked", journey.getPhoneMasked());
        data.put("itemCount", journey.getItemCount());
        data.put("items", items);
        String paramsText = "customer.journey.query|customerId=" + customerId + "|items=" + journey.getItemCount();
        return AgentToolResult.ofQuery(data, paramsText);
    }
}