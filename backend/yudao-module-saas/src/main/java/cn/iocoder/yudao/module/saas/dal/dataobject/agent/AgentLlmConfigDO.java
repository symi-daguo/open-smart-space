/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.agent;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.dal.typehandler.EncryptedStringTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 站内 AI 助手的模型配置（支持多模型）
 *
 * 原设计是「每个租户一行」，现在扩成多行：
 *   - 可以同时存云端模型（DeepSeek / 通义 / 月之暗面 / 智谱 / OpenAI）和本地模型（Ollama / vLLM）
 *   - 同一租户里只有一条 {@code isDefault = true}，助手默认用它
 *   - 每条可以限定「能操作哪些板块」（{@code allowedTools}，空 = 不限制）
 *
 * 没配 / 没启用时助手窗口会明确提示「还没配模型」，
 * 而不是发一个必然失败的请求 —— 这比让人对着转圈的窗口猜要强。
 */
@TableName(value = "agent_llm_config", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class AgentLlmConfigDO extends TenantBaseDO {

    /**
     * 必须显式 ASSIGN_ID：这张表 id 没有自增序列，
     * 用默认策略插入时 id 传 null，PG 直接报 not-null 违规（新增必失败）。
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 配置名称（同租户唯一，如「DeepSeek 主力」「本地 Qwen」） */
    private String name;

    /** 厂商：deepseek/qwen/moonshot/zhipu/baichuan/openai/ollama/vllm/lmstudio/custom */
    private String provider;

    /** 部署方式：cloud 云端 / local 本地自建 */
    private String deployType;

    /** 是否本租户默认模型（服务层保证同时只有一条为 true） */
    private Boolean isDefault;

    /** 是否启用（关掉就不发请求） */
    private Boolean enabled;

    /** OpenAI 兼容 base url，如 https://api.deepseek.com/v1 */
    private String baseUrl;

    /** API Key（AES-GCM 落库；接口只返回尾号掩码，绝不整串外发） */
    @TableField(typeHandler = EncryptedStringTypeHandler.class)
    private String apiKey;

    /** 模型名 */
    private String model;

    private BigDecimal temperature;

    private Integer maxTokens;

    /** 系统提示词，为空时用内置默认 */
    private String systemPrompt;

    /**
     * 允许操作的工具/板块，JSON 数组，如 ["stock.query","customer.query"]。
     * 空或 null 表示不限制（全部可用）。
     */
    private String allowedTools;

    private String remark;
}
