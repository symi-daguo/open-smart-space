/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * plan.create —— 生成正式报价单（写，高风险，默认 needConfirm）
 *
 * <p><b>为什么风险定 high 而不是 medium</b>
 * 它落到客户名下的是一张正式报价单：数量多写一个 0、折扣从 8.5 折写成 0.85 折以外的数，
 * 客户拿着这张单来签约，错的是我们。删掉重来成本不高，但已经发出去的报价收不回来，
 * 所以默认要求人工确认，确认卡上必须能核对金额。
 *
 * <p><b>金额不由模型给</b>
 * 折扣、明细都只是入参，实收由 {@code PlanService.calculate} 重算后落库 ——
 * 模型自己算的数一个字节都不进库。所以这里只需要保证参数传对，
 * 不需要（也不应该）在这里再校验一遍价格。
 *
 * <p><b>deptId 不传是正常的</b>
 * {@code PlanService#resolveDeptId} 会依次取「入参 → 登录人部门 → 0（未分配）」，
 * 模型不知道门店时留空即可，不要替它猜一个门店号 —— 猜错就是把方案挂到别人门店下。
 */
@Component
public class PlanCreateTool implements AgentToolHandler {

    @Resource
    private PlanService planService;

    @Override
    public String toolName() {
        return "plan.create";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanSaveReqVO reqVO = PlanArgs.parse(params, ctx);

        Long planId = planService.createPlan(reqVO);
        // 回读一次拿方案号与实收：这两个数用户要在回答里看到，
        // 而且 PlanService 没有把算价结果返回出来，只能从详情读（同一次请求内的小查询）
        PlanRespVO plan = planService.getPlanDetail(planId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("planId", planId);
        data.put("planNo", plan == null ? null : plan.getPlanNo());
        data.put("name", reqVO.getName());
        data.put("customerId", reqVO.getCustomerId());
        data.put("customerName", plan == null ? null : plan.getCustomerName());
        data.put("itemCount", reqVO.getItems().size());
        data.put("discount", plan == null ? reqVO.getDiscount() : plan.getDiscount());
        data.put("totalAmount", plan == null ? null : plan.getTotalAmount());
        data.put("finalAmount", plan == null ? null : plan.getFinalAmount());
        data.put("status", plan == null ? reqVO.getStatus() : plan.getStatus());

        // 摘要里不写 remark / description：备注常含客户隐私（门禁密码、在家时间段），
        // 审计表是长期留存，写进去等于又开了一个副本
        String paramsText = "plan.create|customer=" + reqVO.getCustomerId()
                + "|name=" + reqVO.getName()
                + "|discount=" + reqVO.getDiscount()
                + "|items=" + reqVO.getItems().size()
                + "|planNo=" + (plan == null ? null : plan.getPlanNo());
        return AgentToolResult.ofWrite(data, planId, paramsText);
    }
}
