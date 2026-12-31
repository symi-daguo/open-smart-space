/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanVariantRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanDesignerService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * plan.floorplan.style —— 生成户型图风格变体，并可按需应用为底图
 *
 * <b>为什么 agent 需要这个工具</b>
 *   「客户觉得底图太丑，换一版」是销售现场高频动作。让 agent 能直接做完
 *   （生成全部风格 → 应用其中一个），比人工点四下面板快得多，也让演示脚本能自动化。
 *
 * <b>风险定级 medium 而不是 low</b>
 *   它会写库（新增变体记录）并可能改当前底图，属于有副作用的操作。
 *   但不会删数据、不会影响点位坐标（变体与原图同尺寸），所以不是 high。
 */
@Component
public class FloorplanStyleTool implements AgentToolHandler {

    @Resource
    private PlanDesignerService planDesignerService;

    @Override
    public String toolName() {
        return "plan.floorplan.style";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long floorplanId = ctx.requireLong(params, "floorplanId");
        // 默认一次出全部风格：销售现场通常要看到几个选项再挑，分四次调没意义
        String style = org.apache.commons.lang3.StringUtils.defaultIfBlank(
                ctx.optString(params, "style"), "all");
        boolean apply = Boolean.TRUE.equals(ctx.optBool(params, "apply"));

        List<PlanFloorplanVariantRespVO> variants =
                planDesignerService.generateVariants(floorplanId, style);

        Long appliedId = null;
        if (apply) {
            // apply=true 时必须指定具体风格，否则不知道该应用哪个
            String target = ctx.optString(params, "applyStyle");
            if (org.apache.commons.lang3.StringUtils.isBlank(target)) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID,
                        "applyStyle", "apply=true 时必须指定要把哪个风格设为底图");
            }
            PlanFloorplanVariantRespVO hit = variants.stream()
                    .filter(v -> target.equals(v.getStyle()))
                    .findFirst()
                    .orElse(null);
            if (hit == null) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                        cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID,
                        "applyStyle", "没有生成风格「" + target + "」，可选：" +
                                variants.stream().map(PlanFloorplanVariantRespVO::getStyle).toList());
            }
            planDesignerService.applyVariant(floorplanId, hit.getId());
            appliedId = hit.getId();
        }

        List<Map<String, Object>> list = new ArrayList<>(variants.size());
        for (PlanFloorplanVariantRespVO v : variants) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("variantId", v.getId());
            row.put("style", v.getStyle());
            row.put("name", v.getName());
            row.put("imageUrl", v.getImageUrl());
            row.put("active", appliedId != null ? appliedId.equals(v.getId()) : v.getActive());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("floorplanId", floorplanId);
        data.put("variants", list);
        data.put("appliedStyle", apply ? ctx.optString(params, "applyStyle") : null);

        // 审计 bizId 记户型图：调用方关心的是「改了哪张图」
        String paramsText = "plan.floorplan.style|floorplan=" + floorplanId
                + "|style=" + style + "|apply=" + apply
                + "|applyStyle=" + ctx.optString(params, "applyStyle");
        return AgentToolResult.ofWrite(data, floorplanId, paramsText);
    }

}
