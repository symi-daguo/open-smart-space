/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 能力状态 Response VO（GET /saas/ai/capability/status）。
 *
 * <p>统一形状：{@code checkedAt + llm + asr + ocr}，不再包一层 items。
 * 状态：{@code available} 已连接 / {@code not_configured} 未配置 / {@code unavailable} 不可用。
 */
@Schema(description = "AI 能力状态 Response VO")
@Data
public class AiCapabilityStatusRespVO {

    @Schema(description = "本次检查时间")
    private LocalDateTime checkedAt;

    @Schema(description = "大模型")
    private StatusItem llm;

    @Schema(description = "语音转写 ASR")
    private StatusItem asr;

    @Schema(description = "票据识别 OCR")
    private StatusItem ocr;

    @Data
    public static class StatusItem {

        @Schema(description = "available / not_configured / unavailable")
        private String status;

        @Schema(description = "状态中文名：已连接 / 未配置 / 不可用")
        private String statusText;

        @Schema(description = "厂商")
        private String provider;

        @Schema(description = "模型名")
        private String model;

        @Schema(description = "探测耗时毫秒（未配置 / 未探测为空）")
        private Long latencyMs;
    }
}
