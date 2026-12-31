/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 排课 Response VO")
@Data
public class EduScheduleRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "班级编号")
    private Long classId;
    @Schema(description = "班级名称（联表回填）")
    private String className;
    @Schema(description = "上课日期")
    private LocalDate lessonDate;
    @Schema(description = "开始时间 HH:mm")
    private String startTime;
    @Schema(description = "结束时间 HH:mm")
    private String endTime;
    @Schema(description = "讲师编号")
    private Long teacherId;
    @Schema(description = "讲师姓名（联表回填）")
    private String teacherName;
    @Schema(description = "教室")
    private String classroom;
    @Schema(description = "本节主题")
    private String topic;
    @Schema(description = "状态：0 待上 1 已上 2 已取消")
    private Integer status;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
