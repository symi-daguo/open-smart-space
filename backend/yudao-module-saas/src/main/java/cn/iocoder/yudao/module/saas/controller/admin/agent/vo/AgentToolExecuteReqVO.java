/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 执行已确认的 Agent 工具 Request VO")
@Data
public class AgentToolExecuteReqVO {

    @Schema(description = "工具名，如 customer.create", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "customer.create")
    @NotBlank(message = "工具名不能为空")
    private String toolName;

    /**
     * 参数原样使用模型当时给出的那一份。
     *
     * <b>为什么不让前端重新拼</b>
     * 重新拼就等于给模型再一次生成参数的机会，可能出现「确认的是张三、执行的是李四」。
     * 用户看到什么，就执行什么。
     */
    @Schema(description = "工具参数，由对话返回的 pending[].args 原样带回")
    private Map<String, Object> args;
}
