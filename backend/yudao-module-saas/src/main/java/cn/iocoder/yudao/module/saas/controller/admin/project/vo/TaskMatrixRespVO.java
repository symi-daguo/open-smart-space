/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 施工矩阵 Response VO —— 8 行（阶段）× 5 列（操作）的二维看板数据
 *
 * 为什么不在前端自己把任务列表拼成矩阵：
 *   行顺序（stage_sort）、列顺序（action_sort）是服务端的概念，
 *   前端若自己 group by 就得复制一份排序规则，模板改一次两边都要改。
 *   这里直接返回「列头 + 行」，前端只负责画格子。
 *
 * 结构：
 *   actions = ["派工","开工","完工","验收","签字"]      ← 列头
 *   stages  = [{ stageName:"深化设计", tasks:[5 个任务] }] ← 8 行
 *
 * tasks 一定按 actionSort 升序、且长度等于 actions.size()：
 * 缺格的话前端会错位（第 3 格的「完工」画到第 2 列），所以 Service 里做了补齐。
 */
@Schema(description = "管理后台 - 施工矩阵 Response VO")
@Data
public class TaskMatrixRespVO {

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "任务总数", example = "40")
    private Integer totalCount;

    @Schema(description = "已完成任务数（状态 >= 2）", example = "14")
    private Integer finishedCount;

    @Schema(description = "进度百分比 0-100", example = "35")
    private Integer progress;

    @Schema(description = "操作列头，按 actionSort 升序")
    private List<String> actions;

    @Schema(description = "阶段行，按 stageSort 升序")
    private List<Stage> stages;

    @Schema(description = "矩阵的一行")
    @Data
    public static class Stage {

        @Schema(description = "阶段顺序 1-8")
        private Integer stageSort;

        @Schema(description = "阶段名", example = "管线敷设")
        private String stageName;

        @Schema(description = "该阶段下的任务，按 actionSort 升序")
        private List<TaskRespVO> tasks;
    }
}
