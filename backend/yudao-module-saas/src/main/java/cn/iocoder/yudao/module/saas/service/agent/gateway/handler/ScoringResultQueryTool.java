/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringResultRespVO;
import cn.iocoder.yudao.module.saas.service.scoring.ScoringService;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * scoring.result.query —— 查导师评分榜单（只读）
 *
 * <p>不传 eventId 返回活动列表；传了返回该活动的榜单。
 * 榜单里的 baseN / droppedVotes 是解释「为什么他是这个分」的关键，一并返回。
 */
@Component
public class ScoringResultQueryTool implements AgentToolHandler {

    @Resource
    private ScoringService scoringService;

    @Override
    public String toolName() {
        return "scoring.result.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long eventId = ctx.optLong(params, "eventId");
        if (eventId == null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("events", scoringService.getEventList());
            return AgentToolResult.ofQuery(data, "查询评分活动列表");
        }
        List<ScoringResultRespVO> rows = scoringService.getResultList(eventId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", rows.size());
        data.put("results", rows);
        return AgentToolResult.ofQuery(data, "查询活动 " + eventId + " 的榜单，共 " + rows.size() + " 位讲师");
    }
}
