/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 批量标记考勤。
 *
 * 一个接口同时覆盖「单条改」和「一键全部到场」：前端把要改的行一起提交，
 * 后端一次写完。逐条调接口在 30 人的班上是 30 次往返。
 */
@Schema(description = "管理后台 - 考勤 批量标记 Request VO")
@Data
public class EduAttendanceMarkReqVO {

    @Schema(description = "标记项列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "标记项不能为空")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "考勤记录编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "考勤记录编号不能为空")
        private Long id;

        @Schema(description = "状态：0 未到 1 到场 2 迟到 3 请假", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "状态不能为空")
        @Min(value = 0, message = "状态取值 0-3")
        @Max(value = 3, message = "状态取值 0-3")
        private Integer status;

        @Schema(description = "备注")
        private String remark;
    }
}
