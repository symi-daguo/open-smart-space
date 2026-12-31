/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAccessOverviewRespVO;

/**
 * Agent 工具权限总览（只读聚合）
 *
 * <p>站内助手的 {@code allowed_tools} 与 API Key 的 {@code agent_tool} 是两套独立配置，
 * 页面上又分散在两处，很容易出现「以为关掉了其实另一条路还开着」。
 * 这里把两层与板块开关合并成一张只读表，用于核对与审计，不修改任何配置。
 */
public interface AgentAccessOverviewService {

    /** 当前租户的工具授权总览 */
    AgentAccessOverviewRespVO getOverview();
}