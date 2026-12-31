/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/** 账龄桶汇总项：桶名 + 桶内未收余额合计 + 笔数 */
@Schema(description = "管理后台 - 应收账龄桶 Response VO")
@Data
public class ReceivableAgingBucketVO {

    @Schema(description = "账龄桶：未到期 / 1-30天 / 31-60天 / 61-90天 / 90天以上")
    private String bucket;

    @Schema(description = "桶内未收余额合计")
    private BigDecimal amount;

    @Schema(description = "桶内笔数")
    private Long count;
}
