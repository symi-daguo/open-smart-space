/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 项目巡检单 Response VO")
@Data
public class ProjectInspectionRespVO {

    @Schema(description = "巡检单编号")
    private Long id;

    @Schema(description = "巡检单号")
    private String inspectionNo;

    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "巡检类型：1 定期 2 专项 3 整改复检")
    private Integer type;
    @Schema(description = "巡检类型文案")
    private String typeLabel;

    @Schema(description = "状态：1 待巡检 2 已巡检 3 有整改项 4 整改完成 5 已作废")
    private Integer status;
    @Schema(description = "状态文案")
    private String statusLabel;

    @Schema(description = "巡检项")
    private List<ProjectInspectionItemVO> items;

    @Schema(description = "巡检人编号")
    private Long inspectorId;
    @Schema(description = "巡检人姓名")
    private String inspectorName;
    @Schema(description = "巡检时间")
    private LocalDateTime inspectTime;

    @Schema(description = "结论说明")
    private String conclusion;
    @Schema(description = "不合格项数量")
    private Integer issueCount;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "整改项列表，仅详情接口返回")
    private List<ProjectInspectionIssueRespVO> issues;

}
