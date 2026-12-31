/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目 Response VO")
@Data
public class ProjectRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "项目编号")
    private String projectNo;

    @Schema(description = "项目名称")
    private String name;

    @Schema(description = "客户编号")
    private Long customerId;

    /** 客户姓名，列表页展示用；由 Controller 批量回填，避免前端再按 id 查一遍 */
    @Schema(description = "客户姓名")
    private String customerName;

    @Schema(description = "报价方案编号")
    private Long planId;

    @Schema(description = "合同编号")
    private Long contractId;

    /** 合同单号（HT2026...）；列表页展示，点进去按 contractId 打开合同详情 */
    @Schema(description = "合同单号")
    private String contractNo;

    /** 签约状态：1 未签约 2 签约中 3 已签约 */
    @Schema(description = "签约状态：1 未签约 2 签约中 3 已签约", example = "1")
    private Integer signStatus;

    @Schema(description = "签约完成时间")
    private LocalDateTime signTime;

    @Schema(description = "施工模板编号")
    private Long templateId;

    @Schema(description = "项目经理编号")
    private Long managerId;

    /** 项目经理姓名，由 Service/Controller 批量回填，避免前端再按 id 查用户表 */
    @Schema(description = "项目经理姓名")
    private String managerName;

    @Schema(description = "状态：1 待开工 2 施工中 3 已完成 4 已作废")
    private Integer status;

    @Schema(description = "计划开工日")
    private LocalDate startDate;

    @Schema(description = "计划完工日")
    private LocalDate planEndDate;

    @Schema(description = "施工地址")
    private String address;

    /**
     * 施工进度百分比（0-100）
     *
     * 由 Service 在分页结果上补算：已完工（status >= 2）的任务数 / 总任务数。
     * 不在 DO 上冗余存 —— 冗余列会在「任务状态改了但进度没同步」时变成脏数据。
     */
    @Schema(description = "施工进度（0-100）", example = "35")
    private Integer progress;

    /**
     * 下一项待办：未完成（status &lt; 2）任务里按 stageSort / actionSort 排在最前的一条；
     * 没有未完成任务时为 null。批量回填，避免卡片逐行查任务。
     */
    @Schema(description = "下一项待办")
    private TaskRespVO nextTask;

    /**
     * 封面图地址。当前项目/方案表都没有真实缩略图字段，统一返回 null，
     * 由前端用线稿兜底；这里绝不编造外链或占位图地址。
     */
    @Schema(description = "封面图地址（无真实资源时为 null）")
    private String coverUrl;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
