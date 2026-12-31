/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - Agent API Key 创建 Request VO")
@Data
public class AgentKeyCreateReqVO {

    @Schema(description = "归属的机器人账号编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "机器人账号不能为空")
    private Long robotUserId;

    @Schema(description = "备注名，便于区分用途", example = "门店助手-演示")
    private String name;

    @Schema(description = "到期时间，为空表示长期有效")
    private LocalDateTime expiresAt;

    @Schema(description = "IP 白名单，英文逗号分隔，支持 IP / CIDR / *", example = "203.0.113.0/24")
    private String ipWhitelist;

    @Schema(description = "每分钟最大调用次数", example = "600")
    @Min(value = 1, message = "限流值最小为 1")
    @Max(value = 60000, message = "限流值最大为 60000")
    private Integer rateLimit;

}
