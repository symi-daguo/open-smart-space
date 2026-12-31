/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 项目统计 Response VO
 *
 * 「签约金额」的口径要说清楚：prj_project 表本身**不存金额**（方案改价时
 * 项目金额要跟着变，冗余存一份就会对不上），所以这里的金额取的是
 * 项目关联方案 plan_main.final_amount（折后总额），按项目创建时间归月。
 * 即：本月新开的项目，一共带来多少合同额。
 *
 * 并且只算 plan_main.status &gt;= 3（已签约 / 施工中 / 已完工）的方案：
 * 草稿和待签单的 final_amount 是报价不是成交额，算进来会让这个数
 * 随销售改折扣而跳动。方案还没签约的项目，金额记 0，但项目数照算。
 */
@Schema(description = "管理后台 - 项目统计 Response VO")
@Data
public class StatsProjectRespVO {

    @Schema(description = "区间内新开项目数", example = "18")
    private Long total = 0L;

    @Schema(description = "按状态分组（1 待开工 2 施工中 3 已完成 4 已作废）")
    private List<StatsCommonVO.CodeCount> byStatus;

    @Schema(description = "按门店分组（含该门店项目数与签约金额）")
    private List<StatsCommonVO.CodeCount> byDept;

    @Schema(description = "本月签约金额（本月新开项目里，方案已签约及以后的折后总额）", example = "386000.00")
    private BigDecimal monthAmount = BigDecimal.ZERO;

    @Schema(description = "上月签约金额（同口径）", example = "302000.00")
    private BigDecimal lastMonthAmount = BigDecimal.ZERO;

    @Schema(description = "签约金额环比（百分比，保留 1 位；上月为 0 时 null）", example = "27.8")
    private BigDecimal monthGrowthRate;

}
