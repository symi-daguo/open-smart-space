/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 施工任务 Response VO
 *
 * 「我的任务」和「矩阵格」共用同一个结构：
 * 矩阵里每格只用到 id / stageName / action / status，
 * 我的任务列表额外用到 task 的 projectName / startTime / endTime。
 */
@Schema(description = "管理后台 - 施工任务 Response VO")
@Data
public class TaskRespVO {

    @Schema(description = "任务编号")
    private Long id;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称（我的任务列表里展示，避免前端再查一次）")
    private String projectName;

    @Schema(description = "阶段名", example = "管线敷设")
    private String stageName;

    @Schema(description = "阶段顺序 1-8")
    private Integer stageSort;

    @Schema(description = "操作名", example = "开工")
    private String action;

    @Schema(description = "操作顺序 1-5")
    private Integer actionSort;

    @Schema(description = "状态：0 待开始 1 进行中 2 已完成 3 已验收 4 已归档")
    private Integer status;

    @Schema(description = "负责人编号")
    private Long ownerId;

    @Schema(description = "实际开始时间")
    private LocalDateTime startTime;

    @Schema(description = "实际完成时间")
    private LocalDateTime endTime;

    @Schema(description = "备注")
    private String remark;
}
