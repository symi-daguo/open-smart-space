/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpaceSceneService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * scene.bind —— 绑定包内场景到本地场景或 HA 原生实体（中风险）
 */
@Component
public class SceneBindTool implements AgentToolHandler {

    @Resource
    private SpaceSceneService sceneService;

    @Override
    public String toolName() {
        return "scene.bind";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        SpaceSceneBindReqVO reqVO = new SpaceSceneBindReqVO();
        reqVO.setPackageId(ctx.requireLong(params, "packageId"));
        reqVO.setSceneKey(ctx.requireString(params, "sceneKey"));
        reqVO.setSceneId(ctx.optLong(params, "sceneId"));
        reqVO.setNativeEntityId(ctx.optString(params, "nativeEntityId"));
        reqVO.setExpectedRevision(ctx.optInt(params, "expectedRevision"));

        SpaceSceneRespVO resp = sceneService.bindScene(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sceneBindingId", resp.getId());
        data.put("packageId", resp.getPackageId());
        data.put("sceneKey", resp.getSceneKey());
        data.put("sceneId", resp.getSceneId());
        data.put("nativeEntityId", resp.getNativeEntityId());
        data.put("bound", resp.getBound());
        data.put("revision", resp.getRevision());

        String paramsText = "scene.bind|package=" + reqVO.getPackageId()
                + "|scene=" + reqVO.getSceneKey()
                + "|local=" + reqVO.getSceneId()
                + "|native=" + reqVO.getNativeEntityId();
        return AgentToolResult.ofWrite(data, resp.getId(), paramsText);
    }
}
