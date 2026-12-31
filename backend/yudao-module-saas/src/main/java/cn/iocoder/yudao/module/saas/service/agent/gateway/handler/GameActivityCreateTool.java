/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.controller.admin.mkt.vo.GameVO;
import cn.iocoder.yudao.module.saas.service.mkt.GameService;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * game.activity.create —— 新建签到抽奖活动（写，需确认）
 *
 * <p>建活动会自动带 8 个默认奖品（图标走 MDI 开源图标库），
 * 所以这个工具只负责把活动壳建起来，奖品调整还是走管理页。
 */
@Component
public class GameActivityCreateTool implements AgentToolHandler {

    @Resource
    private GameService gameService;

    @Override
    public String toolName() {
        return "game.activity.create";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        GameVO.ActivitySave req = new GameVO.ActivitySave();
        req.setName(ctx.requireString(params, "name"));
        Integer type = ctx.optInt(params, "type");
        req.setType(type == null ? 3 : type);
        Integer signPoints = ctx.optInt(params, "signPoints");
        req.setSignPoints(signPoints == null ? 5 : signPoints);
        Integer drawCost = ctx.optInt(params, "drawCost");
        req.setDrawCost(drawCost == null ? 0 : drawCost);
        req.setStreakBonus(ctx.optString(params, "streakBonus"));
        req.setRemark(ctx.optString(params, "remark"));
        Long id = gameService.createActivity(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("activityId", id);
        data.put("name", req.getName());
        return AgentToolResult.ofWrite(data, id, "新建签到抽奖活动「" + req.getName() + "」，已带 8 个默认奖品");
    }
}
