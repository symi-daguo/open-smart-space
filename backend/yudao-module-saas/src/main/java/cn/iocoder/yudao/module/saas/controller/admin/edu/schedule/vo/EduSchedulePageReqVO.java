/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 排课 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class EduSchedulePageReqVO extends PageParam {

    @Schema(description = "班级编号")
    private Long classId;

    @Schema(description = "讲师编号")
    private Long teacherId;

    @Schema(description = "状态：0 待上 1 已上 2 已取消")
    private Integer status;

    @Schema(description = "上课日期起（含）")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate dateFrom;

    @Schema(description = "上课日期止（含）")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate dateTo;
}
