/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPreviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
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
 * plan.preview —— 方案算价试算（只读，低风险，不落库）
 *
 * <p>「把客厅灯带换成 24V 双色温款，总价压到 8000 以内」这类问题，
 * 本质是「同一份配单换个折扣/换几个产品，实收变多少」。
 * 试算不落库，可以反复调，所以不需要人工确认。
 *
 * <p><b>价格击穿最低零售价必须让模型看到</b>
 * {@code PlanService.calculate} 会抛 {@code PLAN_PRICE_BELOW_MIN_RETAIL}，
 * 这里**不吞异常**：那正是「这个价压不下去」的真实业务结论，
 * 吞掉之后模型只能编一个数字出来。
 */
@Component
public class PlanPreviewTool implements AgentToolHandler {

    @Resource
    private PlanService planService;

    @Override
    public String toolName() {
        return "plan.preview";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanSaveReqVO reqVO = PlanArgs.parse(params, ctx);

        PlanPreviewRespVO preview = planService.preview(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("discount", preview.getDiscount());
        data.put("totalAmount", preview.getTotalAmount());
        data.put("productAmount", preview.getProductAmount());
        data.put("surchargeAmount", preview.getSurchargeAmount());
        data.put("installFee", preview.getInstallFee());
        data.put("debugFee", preview.getDebugFee());
        data.put("finalAmount", preview.getFinalAmount());
        data.put("discountAmount", preview.getDiscountAmount());
        data.put("itemCount", reqVO.getItems().size());
        if (preview.getGrossRate() != null) {
            data.put("grossRate", preview.getGrossRate());
        }
        if (Boolean.TRUE.equals(preview.getWarn())) {
            data.put("warn", true);
            data.put("warnMessage", preview.getWarnMessage());
        }
        data.put("items", lines(preview.getItems()));

        String paramsText = "plan.preview|customer=" + reqVO.getCustomerId()
                + "|name=" + reqVO.getName()
                + "|discount=" + reqVO.getDiscount()
                + "|items=" + reqVO.getItems().size();
        return AgentToolResult.ofQuery(data, paramsText);
    }

    /** 逐行明细：模型要能指出「贵在哪一条」 */
    static List<Map<String, Object>> lines(List<PlanRespVO.ItemVO> items) {
        List<Map<String, Object>> list = new ArrayList<>(items == null ? 0 : items.size());
        if (items == null) {
            return list;
        }
        for (PlanRespVO.ItemVO it : items) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("productId", it.getProductId());
            row.put("productName", it.getProductName());
            row.put("productModel", it.getProductModel());
            row.put("quantity", it.getQuantity());
            row.put("originPrice", it.getOriginPrice());
            row.put("finalPrice", it.getFinalPrice());
            row.put("amount", it.getAmount());
            row.put("isGift", it.getIsGift());
            row.put("remark", it.getRemark());
            list.add(row);
        }
        return list;
    }
}
