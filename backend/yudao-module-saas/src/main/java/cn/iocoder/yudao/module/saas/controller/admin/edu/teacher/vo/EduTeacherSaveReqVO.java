/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 讲师 创建/修改 Request VO")
@Data
public class EduTeacherSaveReqVO {

    @Schema(description = "编号（修改时必填）")
    private Long id;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "李老师")
    @NotEmpty(message = "讲师姓名不能为空")
    private String name;

    @Schema(description = "头像 URL")
    private String avatar;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "职称 / 头衔", example = "首席方案导师")
    private String title;

    @Schema(description = "擅长领域，逗号分隔", example = "方案设计,点位规划")
    private String expertise;

    @Schema(description = "简介")
    private String intro;

    @Schema(description = "课时费", example = "800.00")
    private BigDecimal hourlyRate;

    @Schema(description = "累计排课时数", example = "0")
    private BigDecimal totalHours;

    @Schema(description = "状态：0 停用 1 启用", example = "1")
    @NotNull(message = "状态不能为空")
    private Integer status;

    @Schema(description = "排序", example = "0")
    private Integer sort;
}
