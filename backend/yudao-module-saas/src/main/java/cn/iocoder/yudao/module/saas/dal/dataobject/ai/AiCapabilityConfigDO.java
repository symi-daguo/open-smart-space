/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.ai;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.dal.typehandler.EncryptedStringTypeHandler;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * AI 能力配置 DO（llm / asr / ocr）。
 *
 * <p>同一租户每个能力只保留一条配置；{@code apiKey} AES-GCM 落库，
 * 接口只返回尾号掩码，绝不整串外发。{@code extraJson} 为纯文本附加配置，
 * 例如 llm 可填 {@code inputPricePer1k} / {@code outputPricePer1k} 单价。
 */
@TableName(value = "ai_capability_config", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class AiCapabilityConfigDO extends TenantBaseDO {

    /** 大模型 */
    public static final String CAPABILITY_LLM = "llm";
    /** 语音转写 ASR */
    public static final String CAPABILITY_ASR = "asr";
    /** 票据识别 OCR */
    public static final String CAPABILITY_OCR = "ocr";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 能力标识：llm / asr / ocr */
    private String capability;

    /** 厂商 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String provider;

    /** OpenAI 兼容 / 服务接口地址 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String baseUrl;

    /** API Key（AES-GCM 落库；接口只返回尾号掩码） */
    @TableField(typeHandler = EncryptedStringTypeHandler.class, updateStrategy = FieldStrategy.ALWAYS)
    private String apiKey;

    /** 模型名 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String model;

    /** 调用超时毫秒，夹到 1000..120000 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer timeoutMs;

    /** 是否启用 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Boolean enabled;

    /** 附加配置 JSON 文本（单价等，纯文本列，不拆 jsonb） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String extraJson;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
}
