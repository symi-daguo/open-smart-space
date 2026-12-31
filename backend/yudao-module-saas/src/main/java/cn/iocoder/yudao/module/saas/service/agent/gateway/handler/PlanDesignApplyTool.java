/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentApplyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentDocReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * plan.design.apply —— 一次交付整套设计（写，高风险）
 *
 * <p><b>为什么风险是 high</b>
 * 一次调用会写 plan + 户型图 + 房间 + 墙 + 开口 + 点位六张表；
 * {@code mode=replace} 还会先删掉该方案下全部从属行再重建 ——
 * 参数写错就是把用户手工画好的方案整体覆盖掉。所以清单里 mark 为 high、
 * 建议人工确认（是否真的拦截由 agent_tool.need_confirm 决定，网关不在这里硬编码）。
 *
 * <p><b>为什么必须先跑 validate</b>
 * Service 内部已经先校验再落库（有 ERROR 直接抛，零写入），
 * 这里不再重复调一次 —— 重复调只会多一轮产品/设备批量查询。
 *
 * <p><b>bizId 传 planId</b>
 * 审计靠它定位「这次调用改了哪条方案」。写操作不带 bizId 的话，
 * 事后只能看到「有人交付过一个方案」，翻不到具体是哪一单。
 */
@Component
public class PlanDesignApplyTool implements AgentToolHandler {

    @Resource
    private PlanAgentService planAgentService;

    @Override
    public String toolName() {
        return "plan.design.apply";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanDesignDocArgs.bindTenant(ctx);
        PlanAgentDocReqVO doc = PlanDesignDocArgs.parse(params);
        PlanAgentApplyRespVO resp = planAgentService.apply(doc);

        PlanAgentApplyRespVO.Created created = resp.getCreated();
        String paramsText = "plan.design.apply"
                + "|mode=" + (doc == null ? null : doc.getMode())
                + "|planNo=" + (doc == null || doc.getPlan() == null ? null : doc.getPlan().getPlanNo())
                + "|clientKey=" + (doc == null ? null : doc.getClientKey())
                + "|rooms=" + created.getRooms()
                + "|walls=" + created.getWalls()
                + "|openings=" + created.getOpenings()
                + "|items=" + created.getItems();
        // 写操作必须带 bizId：本次新建/更新的方案编号
        return AgentToolResult.ofWrite(PlanDesignDocArgs.asData(resp), resp.getPlanId(), paramsText);
    }
}
