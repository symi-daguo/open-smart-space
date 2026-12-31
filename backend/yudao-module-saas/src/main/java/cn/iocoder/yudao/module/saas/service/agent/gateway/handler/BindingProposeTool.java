/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingProposeResultVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpaceBindingService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * binding.propose —— 为包内对象生成候选设备与差距说明（只读，不落绑定）
 */
@Component
public class BindingProposeTool implements AgentToolHandler {

    @Resource
    private SpaceBindingService bindingService;

    @Override
    public String toolName() {
        return "binding.propose";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long packageId = ctx.requireLong(params, "packageId");
        Long instanceId = ctx.optLong(params, "instanceId");
        BigDecimal minConfidence = ctx.optDecimal(params, "minConfidence");
        String objectIdsRaw = ctx.optString(params, "objectIds");
        List<String> objectIds = objectIdsRaw == null || objectIdsRaw.isBlank() ? null
                : Arrays.stream(objectIdsRaw.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();

        SpaceBindingProposeResultVO result = bindingService.propose(packageId, instanceId, minConfidence, objectIds);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("packageId", packageId);
        data.put("proposals", result.getProposals());
        data.put("skipped", result.getSkipped());

        String paramsText = "binding.propose|package=" + packageId + "|instance=" + instanceId;
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
