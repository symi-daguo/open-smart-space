/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 资金流水 Response VO（只读）
 *
 * 没有 updater / updateTime，因为流水本来就不可改 —— VO 上也不给前端
 * 「可以改」的错觉。
 */
@Schema(description = "管理后台 - 资金流水 Response VO")
@Data
public class FinanceFlowRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "来源凭证编号")
    private Long voucherId;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "方向：1 入账 2 出账")
    private Integer direction;

    @Schema(description = "金额")
    private BigDecimal amount;

    @Schema(description = "本笔之后的部门余额")
    private BigDecimal balanceAfter;

    @Schema(description = "关联单号")
    private String bizNo;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "记账人")
    private String creator;

    @Schema(description = "记账时间")
    private LocalDateTime createTime;
}
