/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 大模型配置保存 Request VO
 *
 * 新增与修改共用：id 为空是新增，否则修改。
 * 上下界（温度 0-2、长度 64-32768）在 Service 里校验 —— 注解报「参数校验失败」用户看不懂，
 * Service 抛业务错误码能直接说「温度必须在 0 到 2 之间」。
 */
@Schema(description = "管理后台 - 大模型配置保存 Request VO")
@Data
public class AgentLlmConfigSaveReqVO {

    @Schema(description = "配置编号（新增时为空）")
    private Long id;

    @Schema(description = "配置名称，同租户唯一", requiredMode = Schema.RequiredMode.REQUIRED, example = "DeepSeek 主力")
    @NotNull(message = "配置名称不能为空")
    private String name;

    @Schema(description = "厂商：deepseek/qwen/moonshot/zhipu/baichuan/openai/ollama/vllm/lmstudio/custom",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "deepseek")
    @NotNull(message = "请选择厂商")
    private String provider;

    @Schema(description = "部署方式：cloud 云端 / local 本地", example = "cloud")
    private String deployType;

    @Schema(description = "接口地址（OpenAI 兼容 base_url）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://api.deepseek.com/v1")
    @NotNull(message = "接口地址不能为空")
    private String baseUrl;

    /**
     * 修改时若前端没动过 Key，会传空或掩码值 —— Service 层识别到这两种情况保留原 Key，
     * 不把掩码串写回库里（写回去就真的用不了了）。
     */
    @Schema(description = "API Key；新增必填，修改时留空表示不改", example = "sk-xxxxxxxx")
    private String apiKey;

    @Schema(description = "模型名", requiredMode = Schema.RequiredMode.REQUIRED, example = "deepseek-chat")
    @NotNull(message = "模型名不能为空")
    private String model;

    @Schema(description = "温度（0-2），留空默认 0.3", example = "0.3")
    private BigDecimal temperature;

    @Schema(description = "最大回复长度（64-32768），留空默认 1024", example = "1024")
    private Integer maxTokens;

    @Schema(description = "系统提示词，留空用内置默认")
    private String systemPrompt;

    @Schema(description = "可操作的工具/板块；空表示不限制", example = "[\"stock.query\",\"customer.query\"]")
    private List<String> allowedTools;

    @Schema(description = "是否启用", example = "true")
    private Boolean enabled;

    @Schema(description = "备注")
    private String remark;
}
