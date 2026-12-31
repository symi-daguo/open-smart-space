/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentVerifyRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * plan.design.verify —— 端到端自检（只读，低风险）
 *
 * <p>交付后确认「真的成了」：方案存在、底图可用、数量与期望一致、房间不越界、
 * 产品/设备有效、点位已放置、孤儿行、以及（传 token 时）分享数据能否取到且价格已剥离。
 * 每一项都真查库/真调装配器 —— 不把「apply 返回成功」当成客户能打开。
 *
 * <p><b>为什么 token 是可选的</b>
 * 没有分享链接时也能做「落库正确性」自检；传了 token 才额外验脱敏。
 * 参数是 token 而不是 shareId，是因为分享页的授权完全压在这个 32 位随机串上，
 * 拿别的 id 反查等于绕开它。
 */
@Component
public class PlanDesignVerifyTool implements AgentToolHandler {

    @Resource
    private PlanAgentService planAgentService;

    @Override
    public String toolName() {
        return "plan.design.verify";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanDesignDocArgs.bindTenant(ctx);
        Long planId = ctx.requireLong(params, "planId");
        String token = ctx.optString(params, "token");
        Integer expectRooms = ctx.optInt(params, "expectRooms");
        Integer expectWalls = ctx.optInt(params, "expectWalls");
        Integer expectItems = ctx.optInt(params, "expectItems");

        PlanAgentVerifyRespVO resp = planAgentService.verify(planId, token, expectRooms, expectWalls, expectItems);

        // 摘要里只写「有没有带 token」，不写 token 明文：审计表长期留存，
        // 明文写进去等于给分享链接开了个副本（虽然落库的是摘要，也没必要把秘密交给摘要函数）
        String paramsText = "plan.design.verify|planId=" + planId
                + "|token=" + (token == null ? "no" : "yes")
                + "|expectRooms=" + expectRooms
                + "|expectWalls=" + expectWalls
                + "|expectItems=" + expectItems
                + "|ok=" + resp.getOk();
        return AgentToolResult.ofQuery(PlanDesignDocArgs.asData(resp), paramsText);
    }
}
