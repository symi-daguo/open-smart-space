/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 项目总览 Response VO
 *
 * 给项目总览抽屉 / 卡片直达页使用：项目信息（含经理名、下一项待办）+
 * 完整任务列表 + 按阶段聚合的摘要。任务列表与阶段摘要都来自 prj_task 真实数据，
 * 缺日期 / 缺负责人的字段保持 null，前端不做编造。
 */
@Schema(description = "管理后台 - 项目总览 Response VO")
@Data
public class ProjectOverviewRespVO {

    @Schema(description = "项目信息（含 managerName / nextTask / progress）")
    private ProjectRespVO project;

    @Schema(description = "下一项待办（与 project.nextTask 一致，便于前端直接取）")
    private TaskRespVO nextTask;

    @Schema(description = "项目全部施工任务，按 stageSort / actionSort 升序")
    private List<TaskRespVO> tasks;

    @Schema(description = "阶段摘要，按 stageSort 升序")
    private List<StageSummary> stageSummary;

    /** 单个阶段的进度摘要 */
    @Schema(description = "阶段摘要")
    @Data
    public static class StageSummary {

        @Schema(description = "阶段顺序 1-8")
        private Integer stageSort;

        @Schema(description = "阶段名", example = "管线敷设")
        private String stageName;

        @Schema(description = "任务总数", example = "5")
        private Integer totalCount;

        @Schema(description = "已完成数（状态 >= 2）", example = "2")
        private Integer finishedCount;

        @Schema(description = "进行中数（状态 = 1）", example = "1")
        private Integer inProgressCount;

        @Schema(description = "未开始数（状态 = 0）", example = "2")
        private Integer pendingCount;

        @Schema(description = "该阶段下一项待办（无未完成任务时为 null）")
        private TaskRespVO nextTask;
    }
}
