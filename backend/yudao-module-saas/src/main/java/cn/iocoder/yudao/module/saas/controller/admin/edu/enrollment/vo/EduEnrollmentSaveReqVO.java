/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 报名 创建/修改 Request VO")
@Data
public class EduEnrollmentSaveReqVO {

    @Schema(description = "编号（修改时必填）")
    private Long id;

    @Schema(description = "学员编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "学员不能为空")
    private Long studentId;

    @Schema(description = "班级编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "班级不能为空")
    private Long classId;

    @Schema(description = "应缴费用", example = "3980.00")
    private BigDecimal fee;

    @Schema(description = "已缴金额", example = "0")
    private BigDecimal paidAmount;

    @Schema(description = "缴费状态：0 未付 1 部分 2 已付 3 已退", example = "0")
    private Integer payStatus;

    @Schema(description = "备注")
    private String remark;
}
