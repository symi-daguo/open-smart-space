package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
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
@AllArgsConstructor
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

}
