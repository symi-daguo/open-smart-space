/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 需求确认单保存 Request VO")
@Data
public class RequirementSaveReqVO {
    private Long id;
    @NotNull(message = "接待编号不能为空")
    private Long receptionId;
    private Long customerId;
    @DecimalMin(value = "0", message = "预算下限不能为负数")
    private BigDecimal budgetMin;
    @DecimalMin(value = "0", message = "预算上限不能为负数")
    private BigDecimal budgetMax;
    @Size(max = 64)
    private String houseType;
    @Size(max = 100)
    private String rooms;
    @DecimalMin(value = "0", message = "面积不能为负数")
    private BigDecimal areaSqm;
    @Size(max = 100)
    private String stylePref;
    @Size(max = 500)
    private String smartFocus;
    @Size(max = 1000)
    private String painPoints;
    @Size(max = 64)
    private String decisionMaker;
    @Size(max = 64)
    private String decisionRole;
    @Size(max = 100)
    private String timeline;
    @Size(max = 1000)
    private String mustHave;
    @Size(max = 1000)
    private String excludeItems;
    private Integer confirmStatus;
    @Size(max = 500)
    private String remark;
}