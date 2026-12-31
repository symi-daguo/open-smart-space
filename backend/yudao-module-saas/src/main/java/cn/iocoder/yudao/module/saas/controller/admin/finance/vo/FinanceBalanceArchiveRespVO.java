/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 结存归档 / 重新归档的结果
 *
 * 除了归档记录编号，还把「这个账期还没结束」的提醒带回去：
 * 允许对当月归档（硬拦会让用户月底忘了归档就彻底没法归档），
 * 但要让用户知道再补录就会让快照过期。
 */
@Schema(description = "管理后台 - 结存归档 Response VO")
@Data
public class FinanceBalanceArchiveRespVO {

    @Schema(description = "归档记录编号", example = "9100000000000000001")
    private Long id;

    @Schema(description = "部门编号", example = "101")
    private Long deptId;

    @Schema(description = "账期 YYYY-MM", example = "yyyy-MM")
    private String period;

    @Schema(description = "是否覆盖了已有归档（true = 重新归档）", example = "false")
    private Boolean overwritten;

    @Schema(description = "账期是否已结束（false 时返回提示语）", example = "true")
    private Boolean periodEnded;

    @Schema(description = "提示语，无提示时为 null",
            example = "账期 yyyy-MM 尚未结束，后续补录凭证会让本次归档过期，建议月末再归档一次")
    private String tip;

    @Schema(description = "归档后的收支合计")
    private FinanceStatisticsRespVO summary;
}
