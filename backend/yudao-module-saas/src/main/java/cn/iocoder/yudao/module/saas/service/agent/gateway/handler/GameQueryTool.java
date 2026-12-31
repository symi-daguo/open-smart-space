/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GamePrizeDO;
import cn.iocoder.yudao.module.saas.service.mkt.GameService;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * game.query —— 查询签到抽奖活动（只读）
 *
 * <p>不传 activityId 返回活动列表（含场次统计），传了则返回该活动详情与奖品配置。
 * 奖品只返回图标名与库存，**不返回权重** —— 概率不对外，避免被反推。
 */
@Component
public class GameQueryTool implements AgentToolHandler {

    @Resource
    private GameService gameService;

    @Override
    public String toolName() {
        return "game.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long activityId = ctx.optLong(params, "activityId");
        if (activityId == null) {
            List<GameActivityDO> list = gameService.getActivityList();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", list.size());
            data.put("activities", list);
            return AgentToolResult.ofQuery(data, "查询签到抽奖活动列表，共 " + list.size() + " 个");
        }
        GameActivityDO activity = gameService.getActivity(activityId);
        List<GamePrizeDO> prizes = gameService.getPrizeList(activityId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("activity", activity);
        data.put("prizes", prizes.stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            m.put("prizeType", p.getPrizeType());
            m.put("points", p.getPoints());
            m.put("total", p.getTotal());
            m.put("remaining", p.getRemaining());
            m.put("iconName", p.getIconName());
            return m;
        }).toList());
        return AgentToolResult.ofQuery(data, "查询活动 " + activity.getName() + " 详情与 " + prizes.size() + " 个奖品");
    }
}
