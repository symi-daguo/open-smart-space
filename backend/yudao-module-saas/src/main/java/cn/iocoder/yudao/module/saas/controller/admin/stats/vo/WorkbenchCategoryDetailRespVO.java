/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "工作台 - 品类销售明细行")
@Data
public class WorkbenchCategoryDetailRespVO {

    @Schema(description = "方案编号")
    private Long planId;

    @Schema(description = "方案单号")
    private String planNo;

    @Schema(description = "方案名称")
    private String planName;

    @Schema(description = "产品名称")
    private String productName;

    @Schema(description = "数量")
    private Integer quantity;

    @Schema(description = "明细金额")
    private BigDecimal amount;

    @Schema(description = "方案创建时间")
    private LocalDateTime planCreateTime;
}
