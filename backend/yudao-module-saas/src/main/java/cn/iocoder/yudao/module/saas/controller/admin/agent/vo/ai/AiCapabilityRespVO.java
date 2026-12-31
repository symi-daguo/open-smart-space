/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 能力配置 Response VO。
 *
 * <p>apiKey 只返回尾号掩码，任何接口都不整串外发。
 */
@Schema(description = "AI 能力配置 Response VO")
@Data
public class AiCapabilityRespVO {

    @Schema(description = "能力标识：llm / asr / ocr")
    private String capability;

    @Schema(description = "能力中文名：大模型 / 语音转写 ASR / 票据识别 OCR")
    private String capabilityName;

    @Schema(description = "厂商")
    private String provider;

    @Schema(description = "接口地址")
    private String baseUrl;

    @Schema(description = "模型名")
    private String model;

    @Schema(description = "API Key 掩码，如 ****a1b2；未配置则为空")
    private String apiKeyMasked;

    @Schema(description = "调用超时毫秒")
    private Integer timeoutMs;

    @Schema(description = "是否启用")
    private Boolean enabled;

    @Schema(description = "是否已配置（启用且有接口地址；llm 也可由大模型默认配置兜底）")
    private Boolean configured;

    @Schema(description = "附加配置 JSON 文本")
    private String extra;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
