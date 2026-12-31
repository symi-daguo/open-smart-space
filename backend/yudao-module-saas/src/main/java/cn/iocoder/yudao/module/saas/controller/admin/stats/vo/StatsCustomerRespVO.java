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
 * 客户统计 Response VO
 *
 * 口径：所有分组统计都只看「区间内新增的客户」（按 create_time 归集）。
 * 为什么不是「区间内存在的客户」：客户统计回答的是「这段时间拉来多少客、
 * 从哪来、谁拉的」，按存量算会让每个月的数字几乎一样，看不出效果。
 */
@Schema(description = "管理后台 - 客户统计 Response VO")
@Data
public class StatsCustomerRespVO {

    @Schema(description = "区间内新增客户数", example = "42")
    private Long total = 0L;

    @Schema(description = "按状态分组（1 资源 2 意向 3 签约 4 流失）")
    private List<StatsCommonVO.CodeCount> byStatus;

    @Schema(description = "按来源渠道分组（channel_id 为空的是「未填渠道」）")
    private List<StatsCommonVO.CodeCount> byChannel;

    @Schema(description = "按业务员分组（owner_id → 员工姓名）")
    private List<StatsCommonVO.CodeCount> byOwner;

    @Schema(description = "本月新增（自然月，不受区间影响）", example = "12")
    private Long monthNew = 0L;

    @Schema(description = "上月新增（自然月）", example = "9")
    private Long lastMonthNew = 0L;

    @Schema(description = "新增环比（百分比，保留 1 位；上月为 0 时返回 null 表示无基数）", example = "33.3")
    private BigDecimal newGrowthRate;

}
