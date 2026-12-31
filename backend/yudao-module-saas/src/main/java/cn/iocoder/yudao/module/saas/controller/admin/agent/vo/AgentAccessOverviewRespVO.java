/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * Agent 工具权限总览（Response VO）
 *
 * <p>把三层的工具授权状态放到同一张表上，方便管理员核对「这个工具到底谁能用」：
 * <ul>
 *   <li>站内助手：模型配置的 {@code allowed_tools} 白名单（空 = 最小集：低风险只读工具）</li>
 *   <li>API Key（MCP / 网关）：{@code agent_tool} 按机器人账号逐个勾选的授权</li>
 *   <li>板块开关：板块关闭时两边都不暴露</li>
 * </ul>
 */
@Schema(description = "管理后台 - Agent 工具权限总览 Response VO")
@Data
public class AgentAccessOverviewRespVO {

    @Schema(description = "工具清单（按板块按目录顺序）")
    private List<ToolItem> tools;

    @Schema(description = "当前租户的 API Key 总数")
    private Integer keyCount;

    @Schema(description = "启用中的 API Key 数")
    private Integer enabledKeyCount;

    @Schema(description = "启用的站内助手模型配置数")
    private Integer enabledLlmCount;

    @Schema(description = "管理后台 - Agent 工具权限总览 单行")
    @Data
    public static class ToolItem {

        @Schema(description = "工具名", example = "device.control")
        private String toolName;

        @Schema(description = "中文名", example = "控制设备")
        private String label;

        @Schema(description = "所属板块编码", example = "iot")
        private String module;

        @Schema(description = "所属板块名称", example = "设备管理")
        private String moduleName;

        @Schema(description = "所属板块当前是否启用")
        private Boolean moduleEnabled;

        @Schema(description = "风险等级：low / medium / high")
        private String riskLevel;

        @Schema(description = "建议是否需要人工确认")
        private Boolean needConfirm;

        @Schema(description = "站内助手是否会暴露该工具（任一启用的模型配置放行）")
        private Boolean chatExposed;

        @Schema(description = "「最小集」默认是否带上它（低风险只读，allowed_tools 为空时生效）")
        private Boolean chatDefault;

        @Schema(description = "放行该工具的模型配置名称（启用中）")
        private List<String> chatConfigNames;

        @Schema(description = "已授权该工具的 API Key 数量（启用中且授权行 enabled=true）")
        private Integer keyGrantCount;

        @Schema(description = "已授权该工具的 API Key 备注名")
        private List<String> keyNames;
    }
}