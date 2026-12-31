/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 调用策略保存
 *
 * 上下界（1-1000 / 1-1000000）放在 Service 里校验而不是只靠注解：
 * 注解报的是「参数校验失败」，接入方看不懂；Service 里抛的是业务错误码，
 * 文案能直接告诉他们「单批最大条数超了」。
 */
@Schema(description = "管理后台 - Agent 调用策略保存 Request VO")
@Data
public class AgentPolicySaveReqVO {

    @Schema(description = "机器人账号编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "机器人账号不能为空")
    private Long robotUserId;

    @Schema(description = "允许调用的时间窗，如 09:00-18:00；为空表示不限")
    private String timeWindow;

    @Schema(description = "单批最大条数（1-1000）", example = "100")
    private Integer maxBatchSize;

    @Schema(description = "每日配额（1-1000000）", example = "10000")
    private Integer dailyQuota;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

}
