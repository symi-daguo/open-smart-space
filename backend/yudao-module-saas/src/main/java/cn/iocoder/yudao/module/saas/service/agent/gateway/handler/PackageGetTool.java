/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpacePackageRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpacePackageService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * package.get —— 按包记录编号读 manifest / 对象 / 场景绑定概要（只读；不含令牌与内网地址）
 */
@Component
public class PackageGetTool implements AgentToolHandler {

    @Resource
    private SpacePackageService packageService;

    @Override
    public String toolName() {
        return "package.get";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long packageId = ctx.requireLong(params, "packageId");

        SpacePackageRespVO detail = packageService.buildDetail(packageService.getPackage(packageId));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("package", detail);
        data.put("objects", detail.getObjects());
        data.put("scenes", detail.getScenes());
        data.put("shell", detail.getShell());
        data.put("handoff", detail.getHandoff());

        String paramsText = "package.get|package=" + packageId;
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
