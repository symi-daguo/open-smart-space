/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创建响应 —— 全系统**唯一**能拿到明文 key 的地方
 *
 * 前端必须在弹窗里提示「只显示一次」，关掉就再也取不回来。
 * 不要把它写进日志、不要塞进操作日志的 requestBody（yudao 的 operatelog 会记录入参，
 * 这里特意用独立 RespVO 而不是复用 DO，就是为了避免明文顺着序列化漏出去）。
 */
@Schema(description = "管理后台 - Agent API Key 创建 Response VO")
@Data
public class AgentKeyCreateRespVO {

    @Schema(description = "Key 编号")
    private Long id;

    @Schema(description = "明文 key，仅此一次返回", example = "oss-example-key-not-a-real-secret")
    private String plainKey;

    @Schema(description = "展示用前缀")
    private String keyPrefix;

    @Schema(description = "备注名")
    private String name;

    @Schema(description = "到期时间")
    private LocalDateTime expiresAt;

}
