/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 考勤 Response VO")
@Data
public class EduAttendanceRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "课次编号")
    private Long scheduleId;
    @Schema(description = "课次描述（联表回填，如 yyyy-MM-dd HH:mm-HH:mm 方案设计）")
    private String scheduleText;
    @Schema(description = "学员编号")
    private Long studentId;
    @Schema(description = "学员姓名（联表回填）")
    private String studentName;
    @Schema(description = "学员手机号（联表回填）")
    private String studentPhone;
    @Schema(description = "状态：0 未到 1 到场 2 迟到 3 请假")
    private Integer status;
    @Schema(description = "签到时间")
    private LocalDateTime checkTime;
    @Schema(description = "备注")
    private String remark;
}
