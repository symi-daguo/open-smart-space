/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 厂商预设 Response VO
 *
 * 「选厂商 → 自动填好 base_url 和常见模型名」比让人去翻各家文档抄地址靠谱得多。
 * 本地部署（Ollama / vLLM / LM Studio）给的是内网地址模板，用户改成自己机器的 IP 即可。
 */
@Schema(description = "管理后台 - 大模型厂商预设 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AgentLlmProviderRespVO {

    @Schema(description = "厂商编码", example = "deepseek")
    private String provider;

    @Schema(description = "厂商名称", example = "深度求索 DeepSeek")
    private String label;

    @Schema(description = "部署方式：cloud / local")
    private String deployType;

    @Schema(description = "是否国内厂商（国内网络可直接访问）")
    private Boolean domestic;

    @Schema(description = "是否必须填 API Key（本地模型通常不用）")
    private Boolean needApiKey;

    @Schema(description = "默认接口地址")
    private String baseUrl;

    @Schema(description = "常见模型名，供下拉选择")
    private List<String> models;

    @Schema(description = "一句话说明")
    private String tip;
}
