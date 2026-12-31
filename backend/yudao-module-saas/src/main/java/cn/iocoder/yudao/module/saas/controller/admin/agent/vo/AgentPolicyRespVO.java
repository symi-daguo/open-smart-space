/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - Agent 调用策略 Response VO")
@Data
public class AgentPolicyRespVO {

    @Schema(description = "编号，为空表示还没保存过、下面返回的是默认值")
    private Long id;

    @Schema(description = "机器人账号编号")
    private Long robotUserId;

    @Schema(description = "是否已经配置过（false = 当前是默认值）")
    private Boolean configured;

    @Schema(description = "允许调用的时间窗")
    private String timeWindow;

    @Schema(description = "单批最大条数")
    private Integer maxBatchSize;

    @Schema(description = "每日配额")
    private Integer dailyQuota;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

}
