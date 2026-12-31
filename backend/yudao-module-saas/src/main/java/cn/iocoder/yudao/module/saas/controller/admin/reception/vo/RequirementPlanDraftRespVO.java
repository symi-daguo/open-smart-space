/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 需求确认单生成方案草稿 Response VO")
@Data
public class RequirementPlanDraftRespVO {

    @Schema(description = "方案编号", example = "1024")
    private Long planId;

    @Schema(description = "方案业务编号", example = "FA2026122800001")
    private String planNo;

    @Schema(description = "方案名称", example = "演示客户 · 需求确认方案草稿")
    private String planName;

    @Schema(description = "是否复用已有草稿；true 表示未重复创建", example = "false")
    private Boolean reused;

    @Schema(description = "方案状态（1 草稿）", example = "1")
    private Integer planStatus;

    @Schema(description = "需求确认单编号", example = "2048")
    private Long requirementId;

    @Schema(description = "接待记录编号", example = "1024")
    private Long receptionId;

    @Schema(description = "客户编号", example = "512")
    private Long customerId;

    @Schema(description = "接待状态（2 表示已转方案）", example = "2")
    private Integer receptionStatus;

    @Schema(description = "接待状态文案", example = "已转方案")
    private String receptionStatusLabel;

}