/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

/** 收款登记 Request VO */
@Schema(description = "管理后台 - 收款登记 Request VO")
@Data
public class ReceivablePlanReceiveReqVO {

    @Schema(description = "应收节点编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "节点编号不能为空")
    private Long id;

    @Schema(description = "本次收款金额，必须大于 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.00")
    @NotNull(message = "本次收款金额不能为空")
    @DecimalMin(value = "0.01", message = "本次收款金额必须大于 0")
    @Digits(integer = 12, fraction = 2, message = "金额最多两位小数")
    private BigDecimal amount;

    @Schema(description = "收款时间，可空；空取当前时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime receiveTime;

    @Schema(description = "备注（本次收款说明；台账表无独立收款备注列，不单独落库）")
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
