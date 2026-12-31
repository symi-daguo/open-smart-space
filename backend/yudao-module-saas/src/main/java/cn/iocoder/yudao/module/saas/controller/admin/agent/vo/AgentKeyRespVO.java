/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Key 列表行 —— **不含 key_hash，也不含明文**
 *
 * keyPrefix 到这里已经是打码后的展示串（前缀 + "****"），
 * 故意做成「后端直接给展示值」，避免哪天有人把这个字段直接拼进 API Key 里用。
 */
@Schema(description = "管理后台 - Agent API Key Response VO")
@Data
public class AgentKeyRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "机器人账号编号")
    private Long robotUserId;

    @Schema(description = "打码后的前缀，如 sk-0123456789ab****")
    private String keyPrefix;

    @Schema(description = "备注名")
    private String name;

    @Schema(description = "到期时间，为空表示长期有效")
    private LocalDateTime expiresAt;

    @Schema(description = "最后使用时间")
    private LocalDateTime lastUsedAt;

    @Schema(description = "IP 白名单")
    private String ipWhitelist;

    @Schema(description = "每分钟最大调用次数")
    private Integer rateLimit;

    @Schema(description = "状态：0 正常 1 停用")
    private Integer status;

    @Schema(description = "是否已过期（后端算好，前端不要自己比时间）")
    private Boolean expired;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
