/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 巡检整改项 Response VO")
@Data
public class ProjectInspectionIssueRespVO {

    @Schema(description = "整改项编号")
    private Long id;

    @Schema(description = "巡检单编号")
    private Long inspectionId;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "整改要求")
    private String description;

    @Schema(description = "整改期限")
    private LocalDate dueDate;

    @Schema(description = "整改状态：1 待整改 2 已整改 3 已复检")
    private Integer status;
    @Schema(description = "整改状态文案")
    private String statusLabel;

    @Schema(description = "复检单号")
    private String recheckNo;
    @Schema(description = "复检时间")
    private LocalDateTime recheckTime;

    @Schema(description = "备注")
    private String remark;

}
