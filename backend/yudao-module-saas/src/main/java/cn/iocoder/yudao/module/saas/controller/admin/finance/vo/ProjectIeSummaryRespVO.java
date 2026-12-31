/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 项目收支 - 顶部汇总条
 *
 * 汇总口径与表格**同一套筛选条件**：
 * 表格里筛了「佛山店 + 10 月签约」，汇总条就是这批项目的合同额与回款，
 * 否则「表里 300 个项目的合同额加起来」和「汇总条 8000 万」对不上，用户第一反应是数据错了。
 */
@Schema(description = "管理后台 - 项目收支汇总 Response VO")
@Data
public class ProjectIeSummaryRespVO {

    @Schema(description = "项目数", example = "128")
    private Long projectCount;

    @Schema(description = "合同总额", example = "8600000.00")
    private BigDecimal contractAmount;

    @Schema(description = "已回款", example = "4300000.00")
    private BigDecimal receivedAmount;

    @Schema(description = "未回款（合同额 - 已回款）", example = "4300000.00")
    private BigDecimal unreceivedAmount;

    /** 整体回款率（%）；合同总额为 0 时为 null，不返回 0 也不抛除零异常 */
    @Schema(description = "整体回款率（%）", example = "50.0")
    private BigDecimal receiveRate;

    /**
     * 未关联项目的收入笔数
     *
     * 这部分钱在账上，但归不到任何项目，所以**没有**被算进「已回款」。
     * 页面必须把这句话说出来 —— 用户看到的回款率偏低时，得知道差额去哪了，
     * 而不是以为系统算错了。
     */
    @Schema(description = "未关联项目的收入笔数", example = "7")
    private Long unlinkedCount;

    @Schema(description = "未关联项目的收入金额", example = "32000.00")
    private BigDecimal unlinkedAmount;
}
