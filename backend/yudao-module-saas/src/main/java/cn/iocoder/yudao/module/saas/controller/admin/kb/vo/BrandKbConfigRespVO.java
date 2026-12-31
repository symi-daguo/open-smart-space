/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 品牌知识库配置 Response VO")
@Data
public class BrandKbConfigRespVO {

    private Long id;
    private Long brandId;
    private String brandName;

    /** 接入方式：builtin / weknora。前端据此显示「本机（pgvector）」或服务地址，并决定表单字段 */
    private String provider;

    private String name;
    private String baseUrl;

    /** 掩码后的 Key，前端只用来判断「配没配」，不可用于调用 */
    private String apiKeyMasked;
    private Boolean hasApiKey;

    private String weknoraTenantId;
    private List<String> knowledgeBaseIds;
    private Boolean enabled;
    private String remark;
    private LocalDateTime createTime;
}
