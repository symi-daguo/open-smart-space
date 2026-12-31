/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * frpc 客户端配置 Response VO
 *
 * content 里带**明文 auth.token**（客户端要拿它去连 frps），
 * 所以这个 VO 只从「查看配置」和「启用隧道」两个接口返回，
 * 且服务层刻意不打印 content 到日志 —— 详见 FrpServiceImpl#getConfig。
 */
@Schema(description = "管理后台 - frpc 客户端配置 Response VO")
@Data
public class FrpConfigRespVO {

    @Schema(description = "配置格式：toml（frp 0.52+）/ ini（0.51 及以前）", example = "toml")
    private String format;

    @Schema(description = "配置文件内容（含明文 token，别贴到公开渠道）")
    private String content;

    @Schema(description = "建议的文件名", example = "frpc-ha-2048.toml")
    private String filename;

    @Schema(description = "启用后服务端访问该 HA 的地址", example = "http://frp.example.com:20001")
    private String accessUrl;

    @Schema(description = "分配的远程端口", example = "20001")
    private Integer remotePort;

}
