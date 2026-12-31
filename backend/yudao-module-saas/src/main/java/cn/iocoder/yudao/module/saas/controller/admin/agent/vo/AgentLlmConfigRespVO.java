/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 大模型配置 Response VO
 *
 * apiKey 只返回掩码（尾号 4 位），任何接口都不整串外发 —— 前端要「换 Key」就直接重填。
 */
@Schema(description = "管理后台 - 大模型配置 Response VO")
@Data
public class AgentLlmConfigRespVO {

    @Schema(description = "配置编号")
    private Long id;

    @Schema(description = "配置名称")
    private String name;

    @Schema(description = "厂商")
    private String provider;

    @Schema(description = "厂商中文名，如「深度求索 DeepSeek」")
    private String providerLabel;

    @Schema(description = "部署方式：cloud / local")
    private String deployType;

    @Schema(description = "是否默认模型")
    private Boolean isDefault;

    @Schema(description = "是否启用")
    private Boolean enabled;

    @Schema(description = "接口地址")
    private String baseUrl;

    @Schema(description = "API Key 掩码，如 ****a1b2；未配置则为空")
    private String apiKeyMask;

    @Schema(description = "是否已配置 API Key（本地模型可以不填）")
    private Boolean apiKeyConfigured;

    @Schema(description = "模型名")
    private String model;

    @Schema(description = "温度")
    private BigDecimal temperature;

    @Schema(description = "最大回复长度")
    private Integer maxTokens;

    @Schema(description = "系统提示词")
    private String systemPrompt;

    @Schema(description = "可操作的工具/板块；空表示不限制")
    private List<String> allowedTools;

    @Schema(description = "可操作板块的中文名，便于列表直接显示")
    private List<String> allowedToolLabels;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
