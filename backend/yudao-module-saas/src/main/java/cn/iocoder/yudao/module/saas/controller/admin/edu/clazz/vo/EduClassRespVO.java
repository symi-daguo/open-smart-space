/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 班级 Response VO")
@Data
public class EduClassRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "班级编码")
    private String code;
    @Schema(description = "班级名称")
    private String name;
    @Schema(description = "课程编号")
    private Long courseId;
    @Schema(description = "课程名称（联表回填）")
    private String courseName;
    @Schema(description = "讲师编号")
    private Long teacherId;
    @Schema(description = "开班日期")
    private LocalDate startDate;
    @Schema(description = "结班日期")
    private LocalDate endDate;
    @Schema(description = "教室")
    private String classroom;
    @Schema(description = "名额上限，0 表示不限")
    private Integer capacity;
    @Schema(description = "已报名人数")
    private Integer enrolled;
    @Schema(description = "学费")
    private BigDecimal fee;
    @Schema(description = "状态：0 未开 1 招生中 2 已满 3 进行中 4 已结课")
    private Integer status;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
