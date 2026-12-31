/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 报名 Response VO")
@Data
public class EduEnrollmentRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "学员编号")
    private Long studentId;
    @Schema(description = "学员姓名（联表回填）")
    private String studentName;
    @Schema(description = "学员手机号（联表回填）")
    private String studentPhone;
    @Schema(description = "班级编号")
    private Long classId;
    @Schema(description = "班级名称（联表回填）")
    private String className;
    @Schema(description = "报名时间")
    private LocalDateTime enrollTime;
    @Schema(description = "应缴费用")
    private BigDecimal fee;
    @Schema(description = "已缴金额")
    private BigDecimal paidAmount;
    @Schema(description = "缴费状态：0 未付 1 部分 2 已付 3 已退")
    private Integer payStatus;
    @Schema(description = "报名状态：0 待审 1 通过 2 驳回 3 取消")
    private Integer status;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
