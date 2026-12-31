/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * frp 组网总览 Response VO
 *
 * 「能访问到 HA」与「能控制设备」是两件事：
 *   这里统计的是**隧道连通性**（access_url 上 /api/ 有没有 HTTP 响应），
 *   401 也算连通 —— 我们没有设备令牌，探活只需要证明隧道通。
 *   真要下发指令，还是走设备模块用实例的 access_token。
 *
 * 状态分组沿用 iot_ha_instance.frp_status：
 *   2 在线 / 3 断开 / 0、1 未探活（配置已生成但还没点刷新）/ 4 客户端未启动。
 */
@Schema(description = "管理后台 - frp 组网总览 Response VO")
@Data
public class FrpOverviewRespVO {

    @Schema(description = "走 frp 的实例总数", example = "12")
    private Integer totalCount;

    @Schema(description = "隧道在线（status=2）", example = "9")
    private Integer onlineCount;

    @Schema(description = "隧道断开（status=3）", example = "2")
    private Integer disconnectedCount;

    @Schema(description = "未探活：配置已生成但没刷新过（status=0/1）", example = "1")
    private Integer notConfiguredCount;

    @Schema(description = "客户端未启动（status=4）")
    private Integer clientNotStartedCount;

    @Schema(description = "逐条隧道明细")
    private List<Tunnel> tunnels;

    /** 单条隧道明细（refresh-status 也复用这个结构返回） */
    @Schema(description = "frp 隧道明细")
    @Data
    public static class Tunnel {

        @Schema(description = "HA 实例编号", example = "1024")
        private Long instanceId;

        @Schema(description = "HA 实例名称", example = "总部 HA")
        private String instanceName;

        @Schema(description = "服务端编号", example = "2048")
        private Long serverId;

        @Schema(description = "服务端名称", example = "示例 frps")
        private String serverName;

        @Schema(description = "分配的远程端口", example = "20001")
        private Integer remotePort;

        @Schema(description = "服务端访问地址", example = "http://frp.example.com:20001")
        private String accessUrl;

        @Schema(description = "frp 状态：0 未配置 1 配置已生成 2 在线 3 断开 4 客户端未启动", example = "2")
        private Integer status;

        @Schema(description = "本次探活结果（成功 / 失败原因）")
        private String message;

        @Schema(description = "最近一次探测成功时间")
        private LocalDateTime lastSeen;

    }

}
