/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentDocReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentValidateRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * plan.design.validate —— 校验设计方案（只读，低风险）
 *
 * <p>零写库，可以反复调。返回的 issues 每条都带 JSON 路径（{@code rooms[3].rectW}），
 * Agent 据此逐条改文档，不必靠猜。
 *
 * <p><b>为什么和 apply 分成两个工具</b>
 * apply 是高危原子写：一次失败整单回滚，但 Agent 会丢掉「到底哪一条不对」的信息。
 * 把校验拆出来单独可调，等于给模型一个「先试错再提交」的廉价通道 ——
 * 这比在 apply 的异常里塞一大段 issues 更好用（异常里塞不下结构化的 path）。
 */
@Component
public class PlanDesignValidateTool implements AgentToolHandler {

    @Resource
    private PlanAgentService planAgentService;

    @Override
    public String toolName() {
        return "plan.design.validate";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanDesignDocArgs.bindTenant(ctx);
        PlanAgentDocReqVO doc = PlanDesignDocArgs.parse(params);
        PlanAgentValidateRespVO resp = planAgentService.validate(doc);

        Map<String, Object> stats = resp.getStats();
        String paramsText = "plan.design.validate"
                + "|mode=" + (doc == null ? null : doc.getMode())
                + "|rooms=" + stats.get("rooms")
                + "|walls=" + stats.get("walls")
                + "|items=" + stats.get("items")
                + "|errors=" + stats.get("errors")
                + "|ok=" + resp.getOk();
        return AgentToolResult.ofQuery(PlanDesignDocArgs.asData(resp), paramsText);
    }
}
