/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OcrConfirmReqVO {
    private Long deptId;
    private Integer bizType;
    private LocalDateTime payTime;
    private String incomeType;
    private String expenseType;
    private Long projectId;
    private Long contractId;
    private Long customerId;
    private String remark;
}
