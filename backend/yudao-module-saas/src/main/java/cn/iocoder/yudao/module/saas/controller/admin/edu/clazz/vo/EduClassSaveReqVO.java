/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 班级 创建/修改 Request VO")
@Data
public class EduClassSaveReqVO {

    @Schema(description = "编号（修改时必填）")
    private Long id;

    @Schema(description = "班级编码", example = "BJ202611060001")
    private String code;

    @Schema(description = "班级名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "11 月方案设计周末班")
    @NotEmpty(message = "班级名称不能为空")
    private String name;

    @Schema(description = "课程编号", example = "1")
    @NotNull(message = "课程不能为空")
    private Long courseId;

    @Schema(description = "讲师编号", example = "1")
    private Long teacherId;

    @Schema(description = "开班日期")
    private LocalDate startDate;

    @Schema(description = "结班日期")
    private LocalDate endDate;

    @Schema(description = "教室", example = "A301")
    private String classroom;

    @Schema(description = "名额上限，0 表示不限", example = "20")
    private Integer capacity;

    @Schema(description = "学费", example = "3980.00")
    private BigDecimal fee;

    @Schema(description = "状态：0 未开 1 招生中 2 已满 3 进行中 4 已结课", example = "1")
    @NotNull(message = "状态不能为空")
    private Integer status;

    @Schema(description = "备注")
    private String remark;
}
