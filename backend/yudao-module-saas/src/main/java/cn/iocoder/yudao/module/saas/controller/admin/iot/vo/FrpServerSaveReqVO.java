/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * frp 服务端 Save Request VO
 *
 * authToken 的三条规矩（和 HA 实例的 accessToken 一致）：
 *   1. 新增时写了就存；
 *   2. 修改时**留空表示不修改** —— 详情接口回的是掩码，直接提交会把真 token 冲成 "abcd***wxyz"；
 *   3. 想清空 token 只能删了重建（frps 不带 token 的场景本来就少见）。
 */
@Schema(description = "管理后台 - frp 服务端 Save Request VO")
@Data
public class FrpServerSaveReqVO {

    @Schema(description = "编号，新增时为空", example = "2048")
    private Long id;

    @Schema(description = "服务端名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "示例 frps")
    @NotEmpty(message = "服务端名称不能为空")
    @Size(max = 64, message = "服务端名称不能超过 64 字")
    private String name;

    @Schema(description = "服务端地址（公网 IP 或域名，不带 http://）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "frp.example.com")
    @NotEmpty(message = "服务端地址不能为空")
    @Size(max = 128, message = "服务端地址不能超过 128 字")
    private String serverAddr;

    @Schema(description = "frps bind_port，默认 7000", example = "7000")
    @Min(value = 1, message = "服务端端口最小 1")
    @Max(value = 65535, message = "服务端端口最大 65535")
    private Integer serverPort;

    @Schema(description = "dashboard 端口，可选", example = "7500")
    @Min(value = 1, message = "dashboard 端口最小 1")
    @Max(value = 65535, message = "dashboard 端口最大 65535")
    private Integer dashboardPort;

    @Schema(description = "认证 token，修改时留空表示不改")
    @Size(max = 128, message = "token 不能超过 128 字")
    private String authToken;

    @Schema(description = "vhost_http_port，可选", example = "80")
    @Min(value = 1, message = "vhost 端口最小 1")
    @Max(value = 65535, message = "vhost 端口最大 65535")
    private Integer vhostHttpPort;

    @Schema(description = "端口池起始（含），默认 20000，最低 1024", example = "20000")
    @Min(value = 1024, message = "端口池起始不能小于 1024")
    @Max(value = 65535, message = "端口池起始不能大于 65535")
    private Integer remotePortStart;

    @Schema(description = "端口池结束（含），默认 20999", example = "20999")
    @Min(value = 1024, message = "端口池结束不能小于 1024")
    @Max(value = 65535, message = "端口池结束不能大于 65535")
    private Integer remotePortEnd;

    @Schema(description = "状态：1 启用 0 停用", example = "1")
    private Integer status;

    @Schema(description = "备注")
    @Size(max = 256, message = "备注不能超过 256 字")
    private String remark;

}
