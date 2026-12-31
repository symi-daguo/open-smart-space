/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneActivateRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpaceSceneService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * scene.activate —— 激活绑定的本地场景或原生场景（高风险，需人工确认）
 */
@Component
public class SceneActivateTool implements AgentToolHandler {

    @Resource
    private SpaceSceneService sceneService;

    @Override
    public String toolName() {
        return "scene.activate";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long packageId = ctx.requireLong(params, "packageId");
        String sceneKey = ctx.requireString(params, "sceneKey");
        Long instanceId = ctx.optLong(params, "instanceId");
        Boolean dryRun = ctx.optBool(params, "dryRun");

        SpaceSceneActivateRespVO resp = sceneService.activateScene(packageId, sceneKey, instanceId, dryRun);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("packageId", packageId);
        data.put("sceneKey", sceneKey);
        data.put("channel", resp.getChannel());
        data.put("totalActions", resp.getTotalActions());
        data.put("successActions", resp.getSuccessActions());
        data.put("failedActions", resp.getFailedActions());
        data.put("unmapped", resp.getUnmapped());
        data.put("results", resp.getResults());

        String paramsText = "scene.activate|package=" + packageId
                + "|scene=" + sceneKey + "|instance=" + instanceId + "|dryRun=" + dryRun;
        return AgentToolResult.ofWrite(data, null, paramsText);
    }
}
