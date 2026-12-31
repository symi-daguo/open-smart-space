/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 助手对话 Request VO")
@Data
public class AgentChatReqVO {

    @Schema(description = "用户问题", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "今天最该先做什么")
    @NotBlank(message = "问题不能为空")
    private String message;

    @Schema(description = "历史消息，元素形如 {role: 'user'|'assistant', content: '...'}；"
            + "后端只取 role 与 content，其他字段一律忽略（前端会把工具步骤一起带回来，不能因此报错）")
    private List<Map<String, Object>> history;

    @Schema(description = "对话日志的会话编号；首次提问不传，后端创建后随结果回传，后续提问带上以续在同一会话")
    private Long sessionId;

    @Schema(description = "归档客户编号（可选）；选中后自动注入客户 360 上下文并把本次问答归档到该客户")
    private Long customerId;

    @Schema(description = "归档项目编号（可选）；不传客户时可仅传项目，由项目反推客户")
    private Long projectId;
}
