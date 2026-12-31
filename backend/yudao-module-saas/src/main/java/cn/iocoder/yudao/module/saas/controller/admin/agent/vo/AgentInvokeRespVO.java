/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * Agent 网关 - 工具调用 Response VO
 */
@Schema(description = "Agent 网关 - 工具调用 Response VO")
@Data
public class AgentInvokeRespVO {

    @Schema(description = "工具名", example = "device.query")
    private String toolName;

    @Schema(description = "被操作对象主键（只读工具为空）", example = "1024")
    private Long bizId;

    @Schema(description = "耗时（毫秒）", example = "37")
    private Integer costMs;

    @Schema(description = "业务数据，结构随工具而定")
    private Object data;

}
