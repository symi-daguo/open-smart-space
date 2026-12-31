/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 可选工具目录的一行
 *
 * needConfirm 是**建议值**：高风险工具默认建议走人工确认，
 * 管理员在保存工具授权时仍然可以按需改掉（改完存在 agent_tool.need_confirm）。
 */
@Schema(description = "管理后台 - Agent 可选工具目录 Response VO")
@Data
@NoArgsConstructor
public class AgentToolCatalogRespVO {

    @Schema(description = "工具名", example = "device.control")
    private String toolName;

    @Schema(description = "中文名", example = "控制设备")
    private String label;

    @Schema(description = "风险等级：low / medium / high", example = "high")
    private String riskLevel;

    @Schema(description = "说明")
    private String description;

    @Schema(description = "建议是否需要人工确认")
    private Boolean needConfirm;

    @Schema(description = "所属板块编码", example = "iot")
    private String module;

    @Schema(description = "所属板块名称", example = "设备管理")
    private String moduleName;

    @Schema(description = "所属板块当前是否启用；关闭后该工具不对模型与外部 Agent 暴露")
    private Boolean moduleEnabled;

    public AgentToolCatalogRespVO(String toolName, String label, String riskLevel,
                                  String description, Boolean needConfirm) {
        this.toolName = toolName;
        this.label = label;
        this.riskLevel = riskLevel;
        this.description = description;
        this.needConfirm = needConfirm;
    }

    /** 复制一份再挂板块状态，避免把「当前租户是否启用」写进静态清单 */
    public AgentToolCatalogRespVO copy() {
        AgentToolCatalogRespVO copy = new AgentToolCatalogRespVO(toolName, label, riskLevel,
                description, needConfirm);
        copy.setModule(module);
        copy.setModuleName(moduleName);
        copy.setModuleEnabled(moduleEnabled);
        return copy;
    }

}
