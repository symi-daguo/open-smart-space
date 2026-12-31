/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 收支凭证 Response VO")
@Data
public class VoucherRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "归属部门编号")
    private Long deptId;

    @Schema(description = "凭证单号")
    private String voucherNo;

    @Schema(description = "收支类型：1 收入 2 支出")
    private Integer bizType;

    @Schema(description = "金额")
    private BigDecimal amount;

    @Schema(description = "收入类别")
    private String incomeType;

    @Schema(description = "支出类别")
    private String expenseType;

    @Schema(description = "关联项目编号")
    private Long projectId;

    @Schema(description = "关联合同编号")
    private Long contractId;

    @Schema(description = "关联客户编号")
    private Long customerId;

    @Schema(description = "收付款方式")
    private Integer payMethod;

    @Schema(description = "收付款时间")
    private LocalDateTime payTime;

    @Schema(description = "收付款账户")
    private String account;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "状态：0 已记账 1 已冲正")
    private Integer status;

    @Schema(description = "是否已删除（沿流水回查来源凭证时可能为 true）", example = "false")
    private Boolean deleted;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
