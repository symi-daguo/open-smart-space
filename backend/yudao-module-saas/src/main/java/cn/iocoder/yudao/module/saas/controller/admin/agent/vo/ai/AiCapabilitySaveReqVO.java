/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 能力配置保存 Request VO（PUT /saas/ai/capability/save）。
 *
 * <p>{@code apiKey} 留空 / null 表示保留原值不覆盖；传 {@code __CLEAR__} 清空。
 */
@Schema(description = "AI 能力配置保存 Request VO")
@Data
public class AiCapabilitySaveReqVO {

    @Schema(description = "能力标识：llm / asr / ocr", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "能力标识不能为空")
    private String capability;

    @Schema(description = "厂商")
    @Size(max = 32, message = "厂商最长 32 字符")
    private String provider;

    @Schema(description = "接口地址")
    @Size(max = 255, message = "接口地址最长 255 字符")
    private String baseUrl;

    @Schema(description = "API Key（留空保留原值；__CLEAR__ 清空）")
    @Size(max = 512, message = "API Key 最长 512 字符")
    private String apiKey;

    @Schema(description = "模型名")
    @Size(max = 96, message = "模型名最长 96 字符")
    private String model;

    @Schema(description = "调用超时毫秒（夹到 1000..120000）")
    private Integer timeoutMs;

    @Schema(description = "是否启用，默认 false")
    private Boolean enabled;

    @Schema(description = "附加配置 JSON 文本（如 llm 单价）")
    @Size(max = 2000, message = "附加配置最长 2000 字符")
    private String extra;

    @Schema(description = "备注")
    @Size(max = 255, message = "备注最长 255 字符")
    private String remark;
}
