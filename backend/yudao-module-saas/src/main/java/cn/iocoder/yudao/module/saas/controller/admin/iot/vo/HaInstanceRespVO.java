/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * HA 实例 Response VO
 *
 * accessToken 永远是掩码（前 6 位 + *** + 后 4 位），真实令牌不出后端。
 * 前端要判断「有没有配过令牌」看 accessTokenConfigured，不要看掩码是否为空。
 */
@Schema(description = "管理后台 - HA 实例 Response VO")
@Data
public class HaInstanceRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "实例名称", example = "总部 HA")
    private String name;

    @Schema(description = "HA 地址", example = "http://192.0.2.10:8123")
    private String baseUrl;

    @Schema(description = "访问令牌（掩码）", example = "eyJhbG***ab12")
    private String accessToken;

    @Schema(description = "是否已配置令牌")
    private Boolean accessTokenConfigured;

    @Schema(description = "部署位置", example = "演示机房")
    private String location;

    @Schema(description = "HA 版本", example = "2026.10.1")
    private String version;

    @Schema(description = "状态：0 未连接 1 在线 2 离线 3 异常", example = "1")
    private Integer status;

    @Schema(description = "最近一次连接成功时间")
    private LocalDateTime lastHeartbeat;

    @Schema(description = "最近一次失败原因")
    private String lastError;

    @Schema(description = "frp 配置 JSON（原样回显，仅供排查）")
    private String frpConfig;

    @Schema(description = "刚生成的 frpc 配置文本，仅「生成 frp 配置」接口返回")
    private String frpConfigText;

    @Schema(description = "刚生成的配置格式：toml / ini，仅「生成 frp 配置」接口返回")
    private String frpConfigFormat;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;


    // ---------- 归属与组网（0.0.3 增量） ----------

    @Schema(description = "所属项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "所属空间编号（为空表示挂在项目级，管全场）", example = "2048")
    private Long spaceId;

    @Schema(description = "项目名称（联表填充，便于列表直接看）")
    private String projectName;

    @Schema(description = "空间名称（联表填充）")
    private String spaceName;

    /**
     * localUrl 是 HA 在内网的真实地址，frp 客户端要靠它；
     * accessUrl 才是服务端实际去访问的地址（直连=localUrl，走 frp 时是映射后的地址）。
     * 两个都要给前端：排障时经常要确认「客户端连的是哪个地址」。
     */
    @Schema(description = "HA 内网地址（frp 客户端用）", example = "http://YOUR-HOST:8123")
    private String localUrl;

    @Schema(description = "服务端实际访问地址", example = "http://frp.example.com:20001")
    private String accessUrl;

    @Schema(description = "是否启用 frp", example = "true")
    private Boolean frpEnabled;

    @Schema(description = "frp 服务端编号")
    private Long frpServerId;

    @Schema(description = "frp 服务端名称（联表填充）")
    private String frpServerName;

    @Schema(description = "frps 上占用的端口", example = "20001")
    private Integer frpRemotePort;

    @Schema(description = "隧道状态：0 未配置 1 配置已生成 2 在线 3 断开 4 客户端未启动", example = "2")
    private Integer frpStatus;

    @Schema(description = "隧道最后一次连通时间")
    private LocalDateTime frpLastSeen;
}
