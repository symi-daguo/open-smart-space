/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.DispatchService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * scene.dispatch —— 执行一个已发布的场景（中风险）
 *
 * 为什么让调用方必须显式给 instanceId：
 * 场景定义（SceneDO.definition）里只存动作，不存「打到哪台 HA」——
 * 同一个场景可以在不同项目的不同实例上跑。网关替它猜实例，
 * 猜错就是「把 3 楼的离家场景打到了 5 楼」，这类错误在日志里很难看出来。
 *
 * 走 DispatchService.dispatch 而不是 dispatchBySystem：
 * 前者会做实例授权校验（能看见 ≠ 能动手），机器人账号同样该受这个约束。
 */
@Component
public class SceneDispatchTool implements AgentToolHandler {

    @Resource
    private DispatchService dispatchService;

    @Override
    public String toolName() {
        return "scene.dispatch";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        DispatchReqVO reqVO = new DispatchReqVO();
        reqVO.setSceneId(ctx.requireLong(params, "sceneId"));
        reqVO.setInstanceId(ctx.requireLong(params, "instanceId"));
        reqVO.setProjectId(ctx.optLong(params, "projectId"));
        reqVO.setVariables(ctx.optString(params, "variables"));

        Long dispatchId = dispatchService.dispatch(reqVO);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dispatchId", dispatchId);
        result.put("sceneId", reqVO.getSceneId());
        result.put("instanceId", reqVO.getInstanceId());

        // 审计的 bizId 记下发的场景（调用方关心的是「他跑了哪个场景」），
        // dispatchId 在返回体里，事后按时间也能对上 dispatch 记录
        String paramsText = "scene.dispatch|scene=" + reqVO.getSceneId()
                + "|instance=" + reqVO.getInstanceId()
                + "|project=" + reqVO.getProjectId()
                + "|vars=" + reqVO.getVariables();
        return AgentToolResult.ofWrite(result, reqVO.getSceneId(), paramsText);
    }

}
