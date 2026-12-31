/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 工作台 - 成员工作量 Response VO
 *
 * 两类口径分开统计：
 *   · 任务：prj_task 按 owner_id 分组，未完成 = status < 2，总数 = 全部任务（排除已删除项目下的任务）
 *   · 管理项目：prj_project 按 manager_id 统计在建项目（status ∈ 1, 2）
 * 两类 userId 合并；排序：未完成数降序 → 总数降序 → userId 升序。
 */
@Schema(description = "管理后台 - 工作台成员工作量 Response VO")
@Data
public class MemberWorkloadRespVO {

    @Schema(description = "成员编号（19 位 ID 序列化为字符串）", example = "100")
    private Long userId;

    @Schema(description = "姓名；账号已删除时为 null", example = "李四")
    private String userName;

    @Schema(description = "未完成任务数（status < 2）", example = "6")
    private Long unfinishedTasks;

    @Schema(description = "全部任务数", example = "18")
    private Long totalTasks;

    @Schema(description = "在建管理项目数", example = "2")
    private Long managingProjects;

    @Schema(description = "在建管理项目名称（最多返回前 5 个；没有则为空列表）")
    private List<String> projectNames;
}
