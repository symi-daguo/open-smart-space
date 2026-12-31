/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 结存对账 Response VO
 *
 * archivedData = 归档行里的数字（快照）
 * currentData  = 按当前凭证重算的数字（实时）
 * diff         = archivedData - currentData，四项全为 0 才算对上
 *
 * 用一套 VO 装三份数据，前端只需要一张「归档 / 现算 / 差异」三列表格。
 */
@Schema(description = "管理后台 - 结存对账 Response VO")
@Data
public class FinanceBalanceCheckRespVO {

    @Schema(description = "部门编号", example = "101")
    private Long deptId;

    @Schema(description = "账期 YYYY-MM", example = "yyyy-MM")
    private String period;

    @Schema(description = "该账期是否存在归档行", example = "true")
    private Boolean archived;

    @Schema(description = "归档行状态：0 未归档/已撤销 1 已归档", example = "1")
    private Integer archiveStatus;

    @Schema(description = "归档值（无归档行时为 null）")
    private FinanceStatisticsRespVO archivedData;

    @Schema(description = "按当前有效凭证现算的值")
    private FinanceStatisticsRespVO currentData;

    @Schema(description = "差异 = 归档值 - 现算值（无归档行时为 null）")
    private FinanceStatisticsRespVO diff;

    @Schema(description = "是否一致：已归档且四项差异全为 0", example = "false")
    private Boolean consistent;
}
