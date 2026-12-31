/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * AI 用量账本 Response VO。
 */
@Schema(description = "AI 用量账本 Response VO")
@Data
public class AiUsageRecordRespVO {

    @Schema(description = "记录编号")
    private Long id;

    @Schema(description = "调用后台用户编号")
    private Long userId;

    @Schema(description = "业务场景")
    private String scene;

    @Schema(description = "模型厂商")
    private String provider;

    @Schema(description = "实际模型名")
    private String model;

    @Schema(description = "调用请求编号")
    private String requestId;

    @Schema(description = "输入 token 数")
    private Integer promptTokens;

    @Schema(description = "输出 token 数")
    private Integer completionTokens;

    @Schema(description = "总 token 数")
    private Integer totalTokens;

    @Schema(description = "本次费用（元）")
    private BigDecimal amount;

    @Schema(description = "费用币种")
    private String currency;

    @Schema(description = "1=成功 2=失败 3=降级")
    private Integer status;

    @Schema(description = "调用耗时毫秒")
    private Integer durationMs;

    @Schema(description = "失败 / 降级原因")
    private String errorMsg;

    @Schema(description = "记账时间")
    private LocalDateTime createTime;
}
