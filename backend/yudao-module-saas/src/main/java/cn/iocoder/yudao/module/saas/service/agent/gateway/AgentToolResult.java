/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway;

import lombok.Getter;

/**
 * 工具执行结果
 *
 * 三个字段各有审计用途，缺一个审计就会退化成「只知道有人调过」：
 *   data        —— 返回给调用方的业务数据
 *   bizId       —— 被操作对象主键，落 agent_audit.biz_id（只读工具为 null）
 *   paramsText  —— 规范化后的入参文本，网关据此算 SHA-256 落 params_digest
 *
 * 为什么 paramsText 由执行器给而不是网关算：
 * 执行器才知道哪些参数真正起了作用（比如 device.control 会把 service 与 data 合并、
 * 场景下发会把 variables 做 JSON 规范化）。网关算只能算原始请求体，摘要对不上后来者看不懂。
 */
@Getter
public class AgentToolResult {

    private final Object data;
    private final Long bizId;
    private final String paramsText;

    private AgentToolResult(Object data, Long bizId, String paramsText) {
        this.data = data;
        this.bizId = bizId;
        this.paramsText = paramsText;
    }

    /** 只读工具：没有作用对象 */
    public static AgentToolResult ofQuery(Object data, String paramsText) {
        return new AgentToolResult(data, null, paramsText);
    }

    /** 写操作：必须带上被操作对象主键，否则审计查不到「改了哪条」 */
    public static AgentToolResult ofWrite(Object data, Long bizId, String paramsText) {
        return new AgentToolResult(data, bizId, paramsText);
    }

}
