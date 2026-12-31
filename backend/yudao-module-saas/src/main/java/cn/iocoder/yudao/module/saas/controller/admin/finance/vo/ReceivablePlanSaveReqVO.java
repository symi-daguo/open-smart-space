/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

/**
 * 应收台账新增 / 修改 Request VO
 *
 * 结构上一定不合法的校验放注解（必填、正数、两位小数）；
 * 「修改后金额不能小于已收金额」这类联动规则放在 Service。
 */
@Schema(description = "管理后台 - 应收台账新增/修改 Request VO")
@Data
public class ReceivablePlanSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "应收节点名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "首期定金")
    @NotBlank(message = "节点名称不能为空")
    @Size(max = 128, message = "节点名称不能超过 128 字")
    private String planName;

    @Schema(description = "收款节点：deposit 定金 / progress 进度款 / final 尾款 / other 其他", example = "deposit")
    @Size(max = 16, message = "节点类型不能超过 16 字")
    private String stage;

    @Schema(description = "应收金额，必须大于 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "20000.00")
    @NotNull(message = "应收金额不能为空")
    @DecimalMin(value = "0.01", message = "应收金额必须大于 0")
    @Digits(integer = 12, fraction = 2, message = "金额最多两位小数")
    private BigDecimal amount;

    @Schema(description = "关联客户编号（可空）")
    private Long customerId;

    @Schema(description = "关联项目编号（可空）")
    private Long projectId;

    @Schema(description = "关联合同编号（可空）")
    private Long contractId;

    @Schema(description = "应收日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate dueDate;

    @Schema(description = "备注")
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
