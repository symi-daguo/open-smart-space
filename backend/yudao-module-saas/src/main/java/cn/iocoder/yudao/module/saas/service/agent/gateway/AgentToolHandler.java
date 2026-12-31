/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway;

import java.util.Map;

/**
 * Agent 工具执行器
 *
 * 一个实现 = 一个可被机器人调用的工具。工具名必须和
 * {@code AgentKeyService#TOOL_CATALOG} 里的名字一字不差 —— 清单是「对外宣称能做什么」，
 * 这里是「实际怎么做」，两者对不上时网关会直接拒绝（AGENT_GATEWAY_TOOL_UNKNOWN）。
 *
 * <b>为什么单独抽接口而不是在网关里写一个大 switch</b>
 *   ① 每加一个工具只新增一个文件，不动网关的鉴权/审计逻辑；
 *   ② 单测/自检脚本可以只测某个工具，不用起整套鉴权；
 *   ③ 执行器注入的是各自领域的 Service，天然隔离 —— 财务工具碰不到 IoT 的 Mapper。
 */
public interface AgentToolHandler {

    /** 工具名，必须与 TOOL_CATALOG 一致 */
    String toolName();

    /**
     * 执行工具
     *
     * @param params 调用方传的业务参数（已由网关做过 JSON 解析）
     * @param ctx    调用上下文：机器人账号、租户、单批上限
     * @return 执行结果，写操作必须带上 bizId
     */
    AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx);

}
