/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * AI 用量记账 Request VO（POST /saas/ai/usage/record）。
 *
 * <p>同 {@code requestId} 幂等：重复上报直接返回已有记录编号，不重复累计。
 */
@Schema(description = "AI 用量记账 Request VO")
@Data
public class AiUsageRecordReqVO {

    @Schema(description = "业务场景，如 chat / extract / summary", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "业务场景不能为空")
    @Size(max = 32, message = "场景最长 32 字符")
    private String scene;

    @Schema(description = "模型厂商")
    @Size(max = 32, message = "厂商最长 32 字符")
    private String provider;

    @Schema(description = "实际模型名")
    @Size(max = 96, message = "模型名最长 96 字符")
    private String model;

    @Schema(description = "调用请求编号；同租户同 requestId 不重复记账")
    @Size(max = 64, message = "请求编号最长 64 字符")
    private String requestId;

    @Schema(description = "输入 token 数")
    private Integer promptTokens;

    @Schema(description = "输出 token 数")
    private Integer completionTokens;

    @Schema(description = "总 token 数（空 / 0 时 = prompt + completion）")
    private Integer totalTokens;

    @Schema(description = "本次费用（元，可空；空则按能力配置单价计算）")
    private BigDecimal amount;

    @Schema(description = "费用币种，默认 CNY")
    @Size(max = 8, message = "币种最长 8 字符")
    private String currency;

    @Schema(description = "1=成功 2=失败 3=降级，默认 1")
    private Integer status;

    @Schema(description = "调用耗时毫秒")
    private Integer durationMs;

    @Schema(description = "失败 / 降级原因")
    @Size(max = 255, message = "失败原因最长 255 字符")
    private String errorMsg;
}
