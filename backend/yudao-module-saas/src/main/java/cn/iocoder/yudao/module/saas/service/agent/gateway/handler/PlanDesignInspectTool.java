/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentInspectRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * plan.design.inspect —— 反向导出设计文档（只读，低风险）
 *
 * <p>把库里现有方案读成与 apply 入参**同构**的文档，key 固定为
 * {@code room-{id}} / {@code wall-{id}} / {@code item-{id}}：
 * Agent 的增量修订就是 {@code inspect → 改 → apply(mode=replace)}，
 * 而 replace 又必须能把文档里的 key 对回既有行（merge 更要靠它），
 * 所以 key 的格式是接口契约的一部分，不能随手改。
 *
 * <p>只读：不写库、不改访问计数。
 */
@Component
public class PlanDesignInspectTool implements AgentToolHandler {

    @Resource
    private PlanAgentService planAgentService;

    @Override
    public String toolName() {
        return "plan.design.inspect";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanDesignDocArgs.bindTenant(ctx);
        Long planId = ctx.requireLong(params, "planId");
        PlanAgentInspectRespVO resp = planAgentService.inspect(planId);

        String paramsText = "plan.design.inspect|planId=" + planId
                + "|floorplanId=" + resp.getFloorplanId()
                + "|rooms=" + resp.getRooms().size()
                + "|walls=" + resp.getWalls().size()
                + "|items=" + resp.getItems().size();
        return AgentToolResult.ofQuery(PlanDesignDocArgs.asData(resp), paramsText);
    }
}
