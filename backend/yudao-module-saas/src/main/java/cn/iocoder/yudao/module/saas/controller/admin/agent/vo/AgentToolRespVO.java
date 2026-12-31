/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 工具清单里的一项（同时也是「可选工具目录」的行结构）
 *
 * label / riskLevel / description 不落库：它们是**工具本身的属性**，
 * 只随代码里的常量清单变化。落库就意味着一改文案要刷一遍所有租户的数据。
 */
@Schema(description = "管理后台 - Agent 工具授权 Response VO")
@Data
public class AgentToolRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "机器人账号编号")
    private Long robotUserId;

    @Schema(description = "工具名", example = "device.control")
    private String toolName;

    @Schema(description = "中文名")
    private String label;

    @Schema(description = "风险等级：low / medium / high")
    private String riskLevel;

    @Schema(description = "说明")
    private String description;

    @Schema(description = "是否允许调用")
    private Boolean enabled;

    @Schema(description = "调用前是否需要人工确认")
    private Boolean needConfirm;

}
