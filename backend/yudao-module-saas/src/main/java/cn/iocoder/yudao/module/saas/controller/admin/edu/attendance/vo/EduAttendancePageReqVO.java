/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 考勤 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class EduAttendancePageReqVO extends PageParam {

    @Schema(description = "课次编号")
    private Long scheduleId;

    @Schema(description = "学员编号")
    private Long studentId;

    @Schema(description = "状态：0 未到 1 到场 2 迟到 3 请假")
    private Integer status;
}
