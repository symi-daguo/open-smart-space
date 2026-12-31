/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作台 - 成员任务明细 Response VO
 */
@Schema(description = "管理后台 - 工作台成员任务明细 Response VO")
@Data
public class MemberTaskRespVO {

    @Schema(description = "任务编号", example = "3072")
    private Long id;

    @Schema(description = "所属项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "所属项目名称；项目已删除时为 null", example = "大锅小区 3-1801 全屋智能")
    private String projectName;

    @Schema(description = "阶段名", example = "管线敷设")
    private String stageName;

    @Schema(description = "阶段顺序 1-8", example = "3")
    private Integer stageSort;

    @Schema(description = "操作名", example = "完工")
    private String action;

    @Schema(description = "操作顺序 1-5", example = "4")
    private Integer actionSort;

    @Schema(description = "状态：0 待开始 1 进行中 2 已完成 3 已验收 4 已归档", example = "1")
    private Integer status;

    @Schema(description = "负责人编号", example = "100")
    private Long ownerId;

    @Schema(description = "实际开始时间；未开始时为 null", nullable = true)
    private LocalDateTime startTime;

    @Schema(description = "实际完成时间；未完成时为 null", nullable = true)
    private LocalDateTime endTime;
}
