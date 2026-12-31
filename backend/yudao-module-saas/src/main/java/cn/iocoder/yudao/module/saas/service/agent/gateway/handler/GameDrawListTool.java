/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameDrawDO;
import cn.iocoder.yudao.module.saas.service.mkt.GameService;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * game.draw.list —— 查中奖记录（只读）
 */
@Component
public class GameDrawListTool implements AgentToolHandler {

    @Resource
    private GameService gameService;

    @Override
    public String toolName() {
        return "game.draw.list";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long activityId = ctx.requireLong(params, "activityId");
        Integer limit = ctx.optInt(params, "limit");
        int size = limit == null || limit <= 0 ? 50 : Math.min(limit, ctx.getMaxBatchSize());
        List<GameDrawDO> list = gameService.getDrawList(activityId, size);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", list.size());
        data.put("records", list);
        return AgentToolResult.ofQuery(data, "查询活动 " + activityId + " 的中奖记录 " + list.size() + " 条");
    }
}
