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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 收支凭证新增 / 修改 Request VO
 *
 * 这里只放「结构上一定不合法」的校验（必填、正数、两位小数）；
 * 「收入必须有收入类别、支出必须有支出类别」这种跟 bizType 联动的规则放在 Service，
 * 因为注解表达不了条件依赖，写在注解里只会让报错信息含糊。
 */
@Schema(description = "管理后台 - 收支凭证新增/修改 Request VO")
@Data
public class VoucherSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "归属部门编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "归属部门不能为空")
    private Long deptId;

    @Schema(description = "收支类型：1 收入 2 支出", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "收支类型不能为空")
    private Integer bizType;

    @Schema(description = "金额，必须大于 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "12800.00")
    @NotNull(message = "金额不能为空")
    @DecimalMin(value = "0.01", message = "金额必须大于 0")
    @Digits(integer = 12, fraction = 2, message = "金额最多两位小数")
    private BigDecimal amount;

    @Schema(description = "收入类别：回款/预收/其他", example = "回款")
    @Size(max = 32, message = "收入类别不能超过 32 字")
    private String incomeType;

    @Schema(description = "支出类别：采购/人工/材料/差旅/其他", example = "采购")
    @Size(max = 32, message = "支出类别不能超过 32 字")
    private String expenseType;

    @Schema(description = "关联项目编号（可空）")
    private Long projectId;

    @Schema(description = "关联合同编号（可空）；收入凭证填它，合同对账按此归集")
    private Long contractId;

    @Schema(description = "关联客户编号（可空）")
    private Long customerId;

    @Schema(description = "收付款方式：1 现金 2 银行 3 微信 4 支付宝 5 承兑", example = "2")
    private Integer payMethod;

    @Schema(description = "收付款时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "收付款时间不能为空")
    private LocalDateTime payTime;

    @Schema(description = "收付款账户", example = "工行 6222****1234")
    @Size(max = 64, message = "收付款账户不能超过 64 字")
    private String account;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注不能超过 512 字")
    private String remark;
}
