/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.Map;

/**
 * Agent 网关 - 工具调用 Request VO
 *
 * <b>key 不放这里，走 X-Api-Key 头</b>：请求体会被各种日志组件（网关、APM、错误上报）
 * 原样打印，key 一旦进了 body 就等于到处留副本；Header 至少能靠日志脱敏规则统一处理。
 */
@Schema(description = "Agent 网关 - 工具调用 Request VO")
@Data
public class AgentInvokeReqVO {

    @Schema(description = "工具名，取自工具清单，如 device.query", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "device.query")
    @NotEmpty(message = "工具名不能为空")
    private String toolName;

    @Schema(description = "业务参数，结构随工具而定", example = "{\"pageNo\":1,\"pageSize\":10}")
    private Map<String, Object> params;

}
