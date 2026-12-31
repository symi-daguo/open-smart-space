/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 助手未配置时的引导内容
 *
 * 为什么要把「默认能读什么、明确不能做什么」写进代码而不是文档：
 *   用户在对话框里第一次用助手时，最想知道的不是「怎么填 API Key」，
 *   而是「它能看我哪些数据、会不会动我的单子」。
 *   这些答案要出现在他提问的那一刻，而不是埋在某个说明文档第三页。
 *
 * 权限口径与本模块的实现严格对齐（见 AgentChatService 的注释）：
 *   只读问答，不写任何业务数据。
 */
final class AgentChatGuide {

    private AgentChatGuide() {
    }

    static Map<String, Object> build() {
        Map<String, Object> guide = new LinkedHashMap<>();

        guide.put("title", "经营助手还没配置大模型");
        guide.put("intro", "配好之后就能直接问「今天先做哪几件」「本月毛利怎么样」这类问题。");

        // 配置步骤：给到能直接照做的程度
        guide.put("steps", List.of(
                "在 agent_llm_config 表里填 base_url、api_key、model（任意 OpenAI 兼容接口）",
                "把同一条记录的 enabled 置为 true",
                "刷新本页即可使用（不需要重启服务）"
        ));
        guide.put("sqlExample",
                "UPDATE agent_llm_config SET base_url='https://api.deepseek.com/v1', "
                        + "api_key='sk-你的密钥', model='deepseek-chat', enabled=true WHERE id=1;");

        // 默认开放的读取范围（这就是用户问的「默认开放的接口权限」）
        guide.put("defaultScopes", List.of(
                "经营看板：今日成交/回款/新客户/新工单，本月签约与回款、目标达成率",
                "在建项目：名称与进度百分比（不含报价与成本明细）",
                "本月日程：日期与事项标题（不含客户电话等联系方式）",
                "风险预警：标题与摘要",
                "待办数量：待跟进客户、待采购到货、待出库、待处理工单"
        ));

        // 明确不能做什么 —— 尤其是删除
        guide.put("denied", List.of(
                "修改任何业务数据（客户、项目、库存、采购、财务凭证一律只读）",
                "删除任何记录；助手不提供删除入口，也不调用删除接口",
                "批量操作（批量删除/批量改状态一律不开放，避免一次误操作清空数据）",
                "调整他人的账号权限，或读取与你无关的租户数据"
        ));

        guide.put("howToAdjust",
                "需要调整范围时，到「Agent 授权」页给机器人账号配角色和菜单权限："
                        + "只授查询类权限（*:query）即可，不要授 delete / delete-list。"
                        + "改完记得清一次 Redis 缓存，否则权限判定会用到旧快照。");

        guide.put("riskNote",
                "特别提醒：delete 与 delete-list（批量删除）这两个权限点一旦授出，"
                        + "就等于允许一次性清空整张表。如果你确实需要助手做删除，"
                        + "建议单独建一个「运营助手」账号并只授单条删除，不授批量。");

        return guide;
    }
}
