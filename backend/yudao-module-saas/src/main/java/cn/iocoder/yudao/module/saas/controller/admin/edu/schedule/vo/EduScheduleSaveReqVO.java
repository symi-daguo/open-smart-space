/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 排课 创建/修改 Request VO")
@Data
public class EduScheduleSaveReqVO {

    @Schema(description = "编号（修改时必填）")
    private Long id;

    @Schema(description = "班级编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "班级不能为空")
    private Long classId;

    @Schema(description = "上课日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "yyyy-MM-dd")
    @NotNull(message = "上课日期不能为空")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate lessonDate;

    @Schema(description = "开始时间 HH:mm", requiredMode = Schema.RequiredMode.REQUIRED, example = "09:00")
    @NotEmpty(message = "开始时间不能为空")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式应为 HH:mm")
    private String startTime;

    @Schema(description = "结束时间 HH:mm", requiredMode = Schema.RequiredMode.REQUIRED, example = "11:30")
    @NotEmpty(message = "结束时间不能为空")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "结束时间格式应为 HH:mm")
    private String endTime;

    @Schema(description = "讲师编号；留空则继承班级主讲讲师", example = "1")
    private Long teacherId;

    @Schema(description = "教室", example = "A301")
    private String classroom;

    @Schema(description = "本节主题", example = "方案点位图实操")
    private String topic;

    @Schema(description = "状态：0 待上 1 已上 2 已取消", example = "0")
    @NotNull(message = "状态不能为空")
    private Integer status;

    @Schema(description = "备注")
    private String remark;
}
