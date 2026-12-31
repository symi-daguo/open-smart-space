/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentSchemaRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * plan.design.schema —— 方案设计文档规格（只读，低风险）
 *
 * <p>Agent 读这一个响应就该能写出合法文档：枚举、字段类型/单位/必填、最小可跑通示例、单批上限。
 * 这是整条交付链的第一步，也是唯一一个「不需要任何业务 id 就能调」的工具 ——
 * 模型不知道 productId / customerId 时，先拿 schema 看示例，再用 {@code product.query}
 * 与 {@code customer.query} 找真实 id，最后才 apply。
 */
@Component
public class PlanDesignSchemaTool implements AgentToolHandler {

    @Resource
    private PlanAgentService planAgentService;

    @Override
    public String toolName() {
        return "plan.design.schema";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanDesignDocArgs.bindTenant(ctx);
        PlanAgentSchemaRespVO schema = planAgentService.schema();
        return AgentToolResult.ofQuery(PlanDesignDocArgs.asData(schema), "plan.design.schema|version=" + schema.getVersion());
    }
}
