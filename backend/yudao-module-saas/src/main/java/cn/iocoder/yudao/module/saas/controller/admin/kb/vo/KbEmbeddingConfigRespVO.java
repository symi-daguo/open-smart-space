/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - embedding 服务配置 Response VO")
@Data
public class KbEmbeddingConfigRespVO {

    @Schema(description = "配置编号；未配置过时为 null")
    private Long id;

    @Schema(description = "供应商，目前只有 qwen（DashScope 的 OpenAI 兼容模式）")
    private String provider;

    @Schema(description = "接口基地址（含 /v1）")
    private String baseUrl;

    /** 只回掩码，整串 Key 绝不外发（与 brand_kb_config 的处理一致） */
    @Schema(description = "掩码后的 API Key，如 sk-a****wxyz")
    private String apiKeyMasked;

    @Schema(description = "是否已配置 Key")
    private Boolean hasApiKey;

    @Schema(description = "模型名，如 text-embedding-v4")
    private String model;

    @Schema(description = "向量维度，必须是 1024（与 kb_chunk.embedding 一致）")
    private Integer dimensions;

    @Schema(description = "单次请求条数，上限 10")
    private Integer batchSize;

    /**
     * 是否启用：1 启用 0 停用
     *
     * 这里是 Integer 不是 Boolean —— 前端 el-switch 用 {@code :active-value="1"}，
     * 返回 true/false 会让开关两个值都对不上、显示成「关」。
     */
    @Schema(description = "是否启用：1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "最后更新时间")
    private LocalDateTime updateTime;

    /**
     * 语义检索是否就绪：配置存在 + 已启用 + 维度一致。
     * false 时后端自动落关键词检索模式，前端可据此提示「当前为关键词模式」。
     */
    @Schema(description = "语义检索是否就绪；false 时当前为关键词检索模式")
    private Boolean ready;
}
