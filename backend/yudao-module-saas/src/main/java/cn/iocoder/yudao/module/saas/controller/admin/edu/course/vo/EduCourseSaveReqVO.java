/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 课程 创建/修改 Request VO")
@Data
public class EduCourseSaveReqVO {

    @Schema(description = "编号（修改时必填）", example = "1")
    private Long id;

    @Schema(description = "课程编码", example = "KC202611060001")
    private String code;

    @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "智能家居方案设计实战")
    @NotEmpty(message = "课程名称不能为空")
    private String name;

    @Schema(description = "封面图 URL")
    private String cover;

    @Schema(description = "分类", example = "方案设计")
    private String category;

    @Schema(description = "难度：1 入门 2 进阶 3 高级", example = "2")
    @NotNull(message = "难度不能为空")
    private Integer level;

    @Schema(description = "一句话简介")
    private String summary;

    @Schema(description = "课程大纲")
    private String outline;

    @Schema(description = "总课时（小时）", example = "24")
    private BigDecimal durationHours;

    @Schema(description = "标准价", example = "3980.00")
    private BigDecimal price;

    @Schema(description = "状态：0 草稿 1 上架 2 下架", example = "1")
    @NotNull(message = "状态不能为空")
    private Integer status;

    @Schema(description = "排序", example = "0")
    private Integer sort;
}
