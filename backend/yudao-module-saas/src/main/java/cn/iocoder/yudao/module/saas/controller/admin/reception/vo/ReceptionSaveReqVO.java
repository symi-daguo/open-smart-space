/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 接待登记新增/修改 Request VO")
@Data
public class ReceptionSaveReqVO {
    private Long id;
    @NotEmpty(message = "客户姓名不能为空")
    @Size(max = 64, message = "客户姓名不能超过 64 个字符")
    private String customerName;
    private Long customerId;
    @Schema(description = "关联项目编号（可选）")
    private Long projectId;
    @Size(max = 32, message = "联系电话不能超过 32 个字符")
    private String mobile;
    @Size(max = 32, message = "接待来源不能超过 32 个字符")
    private String source;
    private Integer status;
    @DecimalMin(value = "0", message = "预算下限不能为负数")
    private BigDecimal budgetMin;
    @DecimalMin(value = "0", message = "预算上限不能为负数")
    private BigDecimal budgetMax;
    @Size(max = 64)
    private String houseType;
    @DecimalMin(value = "0", message = "面积不能为负数")
    private BigDecimal areaSqm;
    @Size(max = 64)
    private String decisionMaker;
    @Size(max = 1000)
    private String demand;
    private Integer priority;
    private Long ownerUserId;
    private Long deptId;
    @Size(max = 255)
    private String nextAction;
    @Size(max = 500)
    private String remark;
}