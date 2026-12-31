/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - embedding 服务配置 Save Req VO")
@Data
public class KbEmbeddingConfigSaveReqVO {

    @Schema(description = "供应商，留空按 qwen 处理")
    private String provider;

    @Schema(description = "接口基地址（含 /v1），留空按 DashScope 默认值处理")
    private String baseUrl;

    /**
     * API Key 语义（写死，前后端都按这个走）：
     *   空串 / 不传 = 不修改现有 Key；传新值才覆盖。
     *
     * 页面拿回来的是掩码值，用户只改模型名时提交的必然是空串。
     * 若无条件覆盖，「改一次模型」就会把 Key 清空 —— 之后所有上传都报
     * 「未配置 embedding 服务」，而且没人能联想到是自己改模型引起的。
     */
    @Schema(description = "API Key；空串表示不修改")
    private String apiKey;

    @Schema(description = "模型名，如 text-embedding-v4")
    private String model;

    @Schema(description = "向量维度，必须 1024（与库表 vector(1024) 一致）")
    private Integer dimensions;

    @Schema(description = "单次请求条数，最大 10")
    private Integer batchSize;

    /**
     * 是否启用：1 启用 0 停用
     *
     * 与 RespVO 一致用 Integer：前端 el-switch 绑 {@code :active-value="1"}，
     * 提交的是数字 1/0；用 Boolean 会让 Jackson 反序列化 1 失败（Boolean 只认 true/false）。
     */
    @Schema(description = "是否启用：1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;
}
