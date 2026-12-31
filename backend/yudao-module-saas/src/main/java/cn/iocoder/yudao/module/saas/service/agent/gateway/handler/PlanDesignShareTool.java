/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentShareReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentShareRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * plan.design.share —— 生成客户分享链接（写，中风险）
 *
 * <p><b>为什么需要这个工具</b>
 * 没有它，Agent 交付完拿不到客户链接，{@code plan.design.verify} 的
 * {@code share.resolves} 永远只能靠「调用方自己想办法拿 token」；
 * 有了它才是 {@code apply → share → verify} 的闭环。
 *
 * <p><b>为什么风险是 medium 而不是 low</b>
 * 它不删改方案数据，但会创建一个**对外免登录可访问**的入口（32 位随机 token）。
 * 发错人/有效期给太长都是真实的信息暴露，所以不能算 low。
 *
 * <p><b>为什么委托 PlanAgentService#share 而不是直接 new PlanShareCreateReqVO 调 PlanShareService</b>
 * 那个方法本身就是 {@code PlanShareService.create} 的薄封装，并且是三条链接拼装逻辑的**唯一来源**
 * （viewer / deck / pptx 的根地址、相对路径兜底、warning 文案都在里面）。
 * 在这里再抄一遍，REST 与网关两套入口的链接迟早会一套对一套错 ——
 * 这正是「两个入口共用同一份 Service」要避免的事。
 * 门店归属校验（{@code DeptScopeUtils.assertSameDept}）仍在 {@code PlanShareServiceImpl#create} 里，未被绕过。
 *
 * <p><b>模式固定为演示（mode=1）</b>
 * 网关是机器人调用，没有「现场验收」的上下文；演示模式下网关/服务都会强制
 * {@code allowDevice=false}，避免 Agent 误开真机。要做验收分享请走管理端页面。
 */
@Component
public class PlanDesignShareTool implements AgentToolHandler {

    @Resource
    private PlanAgentService planAgentService;

    @Override
    public String toolName() {
        return "plan.design.share";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanDesignDocArgs.bindTenant(ctx);

        PlanAgentShareReqVO reqVO = new PlanAgentShareReqVO();
        reqVO.setPlanId(ctx.requireLong(params, "planId"));
        reqVO.setAllowDevice(ctx.optBool(params, "allowDevice"));
        reqVO.setAllowPrice(ctx.optBool(params, "allowPrice"));
        reqVO.setExpireDays(ctx.optInt(params, "expireDays"));
        reqVO.setRemark(ctx.optString(params, "remark"));
        // 不暴露 mode：见类注释，机器人只发演示链接
        reqVO.setMode(1);

        PlanAgentShareRespVO share = planAgentService.share(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", share.getToken());
        data.put("viewerUrl", share.getViewerUrl());
        data.put("deckUrl", share.getDeckUrl());
        data.put("pptxUrl", share.getPptxUrl());
        data.put("expireTime", share.getExpireTime());
        data.put("warning", share.getWarning());

        // 摘要里不写 remark（常含客户姓名/来意），也不写 token（凭证不进摘要）。
        // bizId 用 planId：运维排查「这个方案给谁发过链接」时按 planId 检索最直接。
        String paramsText = "plan.design.share"
                + "|planId=" + reqVO.getPlanId()
                + "|allowDevice=" + reqVO.getAllowDevice()
                + "|allowPrice=" + reqVO.getAllowPrice()
                + "|expireDays=" + reqVO.getExpireDays();
        return AgentToolResult.ofWrite(data, reqVO.getPlanId(), paramsText);
    }
}
