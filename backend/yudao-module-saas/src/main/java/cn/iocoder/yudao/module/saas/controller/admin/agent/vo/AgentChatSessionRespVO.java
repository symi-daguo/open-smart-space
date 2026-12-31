/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 对话会话 Response VO")
@Data
public class AgentChatSessionRespVO {

    @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "来源：1=经营助手 2=知识问答", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer source;

    @Schema(description = "标题（首条提问前 40 字）")
    private String title;

    @Schema(description = "最后活跃时间")
    private LocalDateTime lastTime;

    @Schema(description = "消息条数（问 + 答）")
    private Integer msgCount;

    @Schema(description = "预览：最后一条助手回答前 60 字")
    private String preview;

    @Schema(description = "归档客户编号（可选）")
    private Long customerId;

    @Schema(description = "归档项目编号（可选）")
    private Long projectId;

    @Schema(description = "所属门店编号")
    private Long deptId;

    @Schema(description = "归档客户名称（冗余展示，便于会话列表直接显示）")
    private String customerName;

    @Schema(description = "归档项目名称（冗余展示）")
    private String projectName;

}
