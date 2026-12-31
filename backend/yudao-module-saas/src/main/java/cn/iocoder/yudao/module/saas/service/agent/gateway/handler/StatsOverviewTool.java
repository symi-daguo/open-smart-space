/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.stats.StatsService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * stats.overview.query —— 经营总览（只读，低风险但含金额）
 *
 * <p>返回工作台同口径的 11 个指标 + 12 个月趋势。金额字段受工具权限
 * {@code saas:stats:query} 控制：没有看板权限的账号在工具清单里就看不到它。
 */
@Component
public class StatsOverviewTool implements AgentToolHandler {

    @Resource
    private StatsService statsService;

    @Override
    public String toolName() {
        return "stats.overview.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        // 工作台口径已经按当前登录用户的数据范围聚合，这里不再传部门参数，
        // 避免 Agent 通过一个「可编造的 deptId」看到别的门店经营数据
        return AgentToolResult.ofQuery(statsService.getDashboard(), "stats.overview.query");
    }

}