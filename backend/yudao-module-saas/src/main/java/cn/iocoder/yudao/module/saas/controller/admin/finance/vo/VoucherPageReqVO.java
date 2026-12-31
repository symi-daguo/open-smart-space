/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 收支凭证分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class VoucherPageReqVO extends PageParam {

    @Schema(description = "凭证单号（模糊）", example = "SZ20261028")
    private String voucherNo;

    @Schema(description = "收支类型：1 收入 2 支出", example = "1")
    private Integer bizType;

    @Schema(description = "收入类别", example = "回款")
    private String incomeType;

    @Schema(description = "支出类别", example = "采购")
    private String expenseType;

    @Schema(description = "关联项目编号")
    private Long projectId;

    @Schema(description = "关联客户编号")
    private Long customerId;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "状态：0 已记账 1 已冲正")
    private Integer status;

    @Schema(description = "收付款方式")
    private Integer payMethod;

    @Schema(description = "收付款时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime payTimeBegin;

    @Schema(description = "收付款时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime payTimeEnd;

    @Schema(description = "金额区间-起", example = "1000.00")
    private BigDecimal amountBegin;

    @Schema(description = "金额区间-止", example = "50000.00")
    private BigDecimal amountEnd;
}
