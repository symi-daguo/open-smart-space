/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - Agent 审计日志 Response VO")
@Data
public class AgentAuditRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "API Key 编号")
    private Long apiKeyId;

    @Schema(description = "API Key 备注名（联表填充，key 已被删除时为空）")
    private String keyName;

    @Schema(description = "工具名")
    private String toolName;

    @Schema(description = "入参摘要")
    private String paramsDigest;

    @Schema(description = "被操作的业务对象主键（设备/场景/凭证 id），只读查询为空")
    private Long bizId;

    @Schema(description = "结果码")
    private Integer resultCode;

    @Schema(description = "耗时（毫秒）")
    private Integer costMs;

    @Schema(description = "调用方 IP")
    private String ip;

    @Schema(description = "调用时间")
    private LocalDateTime createTime;

}
