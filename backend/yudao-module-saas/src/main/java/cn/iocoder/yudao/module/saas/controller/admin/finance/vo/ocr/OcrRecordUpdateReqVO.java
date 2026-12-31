/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class OcrRecordUpdateReqVO {
    @NotNull(message = "记录编号不能为空")
    private Long id;
    private BigDecimal totalAmount;
    private BigDecimal taxAmount;
    @Size(max = 64, message = "发票号不能超过 64 字")
    private String invoiceNo;
    private Integer bizType;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
