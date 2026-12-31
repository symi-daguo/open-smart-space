/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 品牌知识库配置新增/修改 Request VO")
@Data
public class BrandKbConfigSaveReqVO {

    @Schema(description = "编号，修改时传")
    private Long id;

    @Schema(description = "品牌编号，空表示公共知识库")
    private Long brandId;

    /**
     * 显式清空归属品牌（改成公共库）。
     *
     * <p>为什么需要这个独立标记：JSON 里 {@code brandId=null} 和「请求体里根本没有 brandId 字段」
     * 在 Java 侧反序列化后都是 null，无法区分「要清空」和「不修改」。
     * 没有它，把品牌专属配置改回公共库会静默失败（品牌保持原值，前端看不出任何异常）。
     */
    @Schema(description = "true 表示把归属品牌清空（改成公共库）")
    private Boolean clearBrandId;

    /**
     * 接入方式：builtin 内置 pgvector 引擎 / weknora 外部服务
     *
     * 不加 @NotBlank：编辑页允许不传（不传=不改，与 brandId 同款处理），
     * 新建时由 Service 兜底成 weknora（见 BrandKbServiceImpl.copyToEntity）。
     */
    @Schema(description = "接入方式：builtin / weknora，新建不传默认 weknora", example = "builtin")
    private String provider;

    @Schema(description = "配置名", requiredMode = Schema.RequiredMode.REQUIRED, example = "产品手册")
    @NotBlank(message = "配置名不能为空")
    @Size(max = 64, message = "配置名不能超过 64 字")
    private String name;

    /**
     * 服务地址
     *
     * 不加 @NotBlank：内置引擎没有外部地址（前端在 builtin 时传空串）。
     * 之前加 @NotBlank 会让「新建一个内置知识库」必然 400「服务地址不能为空」，
     * 而表单上根本没有这个输入框可填 —— 整条内置链路因此在保存这一步就断了。
     * 「weknora 必须有地址」由前端表单规则保证（config/index.vue:245-247）。
     */
    @Schema(description = "服务地址；builtin 时为空", example = "https://kb.example.com:8080")
    private String baseUrl;

    @Schema(description = "API Key；修改时留空表示不改")
    private String apiKey;

    @Schema(description = "WeKnora 空间 ID")
    private String weknoraTenantId;

    @Schema(description = "限定可检索的知识库 ID 列表，空表示全部")
    private List<String> knowledgeBaseIds;

    @Schema(description = "是否启用")
    private Boolean enabled;

    @Schema(description = "备注")
    private String remark;
}
