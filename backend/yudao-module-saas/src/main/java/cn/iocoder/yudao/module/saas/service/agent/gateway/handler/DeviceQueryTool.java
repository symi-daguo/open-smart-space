/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DevicePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.DeviceService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * device.query —— 查询设备列表与实时状态（只读，低风险）
 *
 * 走的是后台同一个 DeviceService.getDevicePage，因此**天然继承实例级授权过滤**：
 * 网关在执行前把机器人账号塞进安全上下文，getAccessibleInstanceIds 按该账号算可见范围。
 * 不这样做就要在网关里再写一遍过滤逻辑，两处早晚会漂移。
 */
@Component
public class DeviceQueryTool implements AgentToolHandler {

    @Resource
    private DeviceService deviceService;

    @Override
    public String toolName() {
        return "device.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        DevicePageReqVO reqVO = new DevicePageReqVO();
        // pageSize 是分页大小，不是批量提交条数 —— 走 checkBatch 会拿 DEFAULT_MAX_BATCH(20) 去卡，
        // 而 schema 向模型声明的是上限 50，导致模型按 50 要数据时必然报「超过单批上限」。
        int pageSize = Math.max(1, Math.min(ctx.pageSize(params), 50));
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(pageSize);
        reqVO.setInstanceId(ctx.optLong(params, "instanceId"));
        reqVO.setProjectId(ctx.optLong(params, "projectId"));
        reqVO.setDomain(ctx.optString(params, "domain"));
        reqVO.setKeyword(ctx.optString(params, "keyword"));

        PageResult<DeviceRespVO> page = deviceService.getDevicePage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (DeviceRespVO device : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("deviceId", device.getId());
            row.put("entityId", device.getEntityId());
            row.put("friendlyName", device.getFriendlyName());
            row.put("domain", device.getDomain());
            row.put("state", device.getState());
            row.put("available", device.getAvailable());
            row.put("instanceId", device.getInstanceId());
            row.put("instanceName", device.getInstanceName());
            row.put("areaName", device.getAreaName());
            row.put("roomName", device.getRoomName());
            row.put("projectId", device.getProjectId());
            row.put("projectName", device.getProjectName());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "device.query|instance=" + reqVO.getInstanceId()
                + "|project=" + reqVO.getProjectId()
                + "|domain=" + reqVO.getDomain()
                + "|keyword=" + reqVO.getKeyword();
        return AgentToolResult.ofQuery(data, paramsText);
    }

}
