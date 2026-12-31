/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpaceBindingService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * binding.set —— 保存对象绑定（中风险，需人工确认）
 */
@Component
public class BindingSetTool implements AgentToolHandler {

    @Resource
    private SpaceBindingService bindingService;

    @Override
    public String toolName() {
        return "binding.set";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        SpaceBindingSaveReqVO reqVO = new SpaceBindingSaveReqVO();
        reqVO.setPackageId(ctx.requireLong(params, "packageId"));
        reqVO.setObjectId(ctx.requireString(params, "objectId"));
        reqVO.setDeviceId(ctx.optLong(params, "deviceId"));
        reqVO.setInstanceId(ctx.optLong(params, "instanceId"));
        reqVO.setEntityId(ctx.optString(params, "entityId"));
        reqVO.setSource(ctx.optString(params, "source"));
        reqVO.setForce(ctx.optBool(params, "force"));
        reqVO.setUnbind(ctx.optBool(params, "unbind"));
        reqVO.setExpectedRevision(ctx.optInt(params, "expectedRevision"));

        SpaceBindingRespVO resp = bindingService.saveBinding(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bindingId", resp.getId());
        data.put("packageId", resp.getPackageId());
        data.put("objectId", resp.getObjectId());
        data.put("deviceId", resp.getDeviceId());
        data.put("entityId", resp.getEntityId());
        data.put("domain", resp.getDomain());
        data.put("bindStatus", resp.getBindStatus());
        data.put("revision", resp.getRevision());

        String paramsText = "binding.set|package=" + reqVO.getPackageId()
                + "|object=" + reqVO.getObjectId()
                + "|device=" + reqVO.getDeviceId()
                + "|instance=" + reqVO.getInstanceId();
        return AgentToolResult.ofWrite(data, resp.getId(), paramsText);
    }
}
