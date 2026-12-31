/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.commission.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CommissionSettlementCreateReqVO {
    private Long ruleId;
    @NotNull(message = "结算开始时间不能为空")
    private LocalDateTime beginTime;
    @NotNull(message = "结算结束时间不能为空")
    private LocalDateTime endTime;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
    private Long deptId;
}
