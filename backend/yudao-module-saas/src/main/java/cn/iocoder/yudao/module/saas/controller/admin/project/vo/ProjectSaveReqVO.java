/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 项目新增 / 修改 Request VO
 *
 * 必填只有两个：部门 + 项目名。
 * 客户、方案、合同、模板全部可空 —— 现场经常先建项目再补方案，
 * 强制要求方案齐了才能建项目，反而逼着业务在系统外记一笔。
 *
 * 这里刻意不暴露 contractId / status：
 *   · contractId 由签约链路（ProjectSignService）独占写入；
 *   · status 只能走 ProjectController 的独立状态机接口。
 * 通用 update 若还能改这两列，就能绕过签约占位与状态流转。
 */
@Schema(description = "管理后台 - 项目新增/修改 Request VO")
@Data
public class ProjectSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "部门编号（门店/区域）", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "必须选择所属门店/部门")
    private Long deptId;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "大锅小区 3-1801 全屋智能")
    @NotEmpty(message = "项目名称不能为空")
    @Size(max = 128, message = "项目名称不能超过 128 字")
    private String name;

    @Schema(description = "客户编号", example = "1")
    private Long customerId;

    @Schema(description = "报价方案编号", example = "1")
    private Long planId;

    @Schema(description = "施工模板编号；为空则用内置的 8 节点 × 5 操作默认流程", example = "1")
    private Long templateId;

    @Schema(description = "项目经理编号，创建时作为 40 条任务的默认负责人", example = "1")
    private Long managerId;

    @Schema(description = "计划开工日", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @Schema(description = "计划完工日", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate planEndDate;

    @Schema(description = "施工地址", example = "大锅小区 3 栋 1801")
    @Size(max = 255, message = "施工地址不能超过 255 字")
    private String address;
}
