/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * frp 配置生成 Request VO
 *
 * local_ip / local_port 不让填：它们就是实例自身的 host 与端口，
 * 让人手填就会出现「填了 A 实例的地址、存到 B 实例上」这种错配。
 */
@Schema(description = "管理后台 - frp 配置生成 Request VO")
@Data
public class FrpConfigReqVO {

    @Schema(description = "frp 服务端地址（公网 IP 或域名）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "frp.example.com")
    @NotEmpty(message = "frp 服务端地址不能为空")
    @Size(max = 128, message = "frp 服务端地址不能超过 128 字")
    private String serverAddr;

    @Schema(description = "frp 服务端口，默认 7000", example = "7000")
    private Integer serverPort;

    @Schema(description = "映射到公网的远端端口", requiredMode = Schema.RequiredMode.REQUIRED, example = "18123")
    private Integer remotePort;

    /**
     * 配置格式：toml / ini，不填按 toml
     *
     * 0.52 起 frp 把配置格式从 INI 换成 TOML，两种格式互不兼容；
     * 现场装的版本不由我们决定，所以让用户选，默认 TOML（新装的主流）。
     */
    @Schema(description = "配置格式：toml（frp 0.52+，默认）/ ini（0.51 及以前）", example = "toml")
    @Size(max = 8, message = "配置格式只能是 toml 或 ini")
    private String format;

}
