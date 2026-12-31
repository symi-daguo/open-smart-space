/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.HaInstanceService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * iot.instance.query —— 查询 HA 实例列表（只读，低风险）。
 *
 * <p>为什么需要这个工具：`scene.dispatch` 的 `instanceId` 是必填且**故意不让网关猜**
 * （见 SceneDispatchTool 的注释：猜错就是「把 3 楼的离家场景打到 5 楼」）。
 * 但原来没有任何工具能让模型拿到 instanceId，导致「执行回家场景」这类指令
 * 模型只能反复查别的数据然后放弃。补上这个工具，模型就能先列实例、再下发。
 *
 * <p>安全：**绝不返回 accessToken** —— 那是能直接控制客户 HA 的长期令牌，
 * 一旦进了审计日志或模型上下文就等于泄露。只给 id / 名称 / 位置 / 状态。
 */
@Component
public class IotInstanceQueryTool implements AgentToolHandler {

    @Resource
    private HaInstanceService haInstanceService;

    @Override
    public String toolName() {
        return "iot.instance.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        List<HaInstanceRespVO> all = haInstanceService.getInstanceSimpleList();
        String keyword = ctx.optString(params, "keyword");

        List<Map<String, Object>> list = new ArrayList<>(all.size());
        for (HaInstanceRespVO inst : all) {
            if (keyword != null && !keyword.isBlank()) {
                String hay = (inst.getName() == null ? "" : inst.getName())
                        + (inst.getLocation() == null ? "" : inst.getLocation());
                if (!hay.contains(keyword)) {
                    continue;
                }
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("instanceId", inst.getId());
            row.put("name", inst.getName());
            row.put("location", inst.getLocation());
            row.put("version", inst.getVersion());
            row.put("status", inst.getStatus());
            row.put("lastHeartbeat", inst.getLastHeartbeat());
            // 不返回 baseUrl / accessToken / frp 配置：前两者是内网地址与令牌，
            // 后者是运维配置，模型拿到也用不上，反而扩大泄露面。
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", list.size());
        data.put("list", list);

        return AgentToolResult.ofQuery(data, "iot.instance.query|keyword=" + keyword);
    }
}
