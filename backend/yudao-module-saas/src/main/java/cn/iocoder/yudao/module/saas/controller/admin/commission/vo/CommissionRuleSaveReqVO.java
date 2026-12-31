/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.commission.vo;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CommissionRuleSaveReqVO {
    private Long id;
    @NotBlank(message = "规则名称不能为空")
    @Size(max = 100, message = "规则名称不能超过 100 字")
    private String name;
    private Integer bizType;
    @NotNull(message = "提成比例不能为空")
    @DecimalMin(value = "0", message = "提成比例不能小于 0")
    private BigDecimal rate;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    private Integer status;
    private Long deptId;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
