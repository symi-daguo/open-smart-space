/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * frp 服务端 Response VO
 *
 * authToken 永远是掩码（前 6 + *** + 后 4），真实 token 只在「查看客户端配置」接口
 * 生成的那段文本里出现一次 —— 这是客户端需要明文的仅有场景。
 */
@Schema(description = "管理后台 - frp 服务端 Response VO")
@Data
public class FrpServerRespVO {

    @Schema(description = "编号", example = "2048")
    private Long id;

    @Schema(description = "服务端名称", example = "示例 frps")
    private String name;

    @Schema(description = "服务端地址", example = "frp.example.com")
    private String serverAddr;

    @Schema(description = "frps bind_port", example = "7000")
    private Integer serverPort;

    @Schema(description = "dashboard 端口", example = "7500")
    private Integer dashboardPort;

    @Schema(description = "认证 token（掩码）", example = "abcd12***wxyz")
    private String authToken;

    @Schema(description = "是否已配置 token")
    private Boolean authTokenConfigured;

    @Schema(description = "vhost_http_port", example = "80")
    private Integer vhostHttpPort;

    @Schema(description = "端口池起始", example = "20000")
    private Integer remotePortStart;

    @Schema(description = "端口池结束", example = "20999")
    private Integer remotePortEnd;

    @Schema(description = "端口池容量", example = "1000")
    private Integer portCapacity;

    @Schema(description = "状态：1 启用 0 停用", example = "1")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
