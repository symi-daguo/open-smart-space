/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 对话消息 Response VO")
@Data
public class AgentChatMessageRespVO {

    @Schema(description = "消息编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sessionId;

    @Schema(description = "角色：1=用户 2=助手", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer role;

    @Schema(description = "正文")
    private String content;

    @Schema(description = "agent 的工具调用链：[{tool,label,ok,note}]；知识问答为 null")
    private List<Map<String, Object>> toolSteps;

    @Schema(description = "知识问答的引用：[{title,content,score,headingPath}]；经营助手为 null")
    private List<Map<String, Object>> refs;

    @Schema(description = "本次回答耗时（毫秒）")
    private Integer costMs;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
