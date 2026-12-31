/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 数据统计 - 公共小对象
 *
 * 统计板块是「纯读聚合」模块，返回体里全是汇总结果，没有实体 DO。
 * 五个统计页 + 工作台一共 30 多个聚合结果，如果每个都建一个 VO 文件，
 * 会得到一堆只有 3 行的类 —— 所以把结构完全相同的几种行收敛到这里。
 *
 * {@link CodeCount} 是唯一的「通用分组行」：状态分组、渠道分组、业务员分组、
 * 供应商分组、月度趋势、收支分类，全都是「一个键 + 一个名字 + 条数 + 金额」。
 * 数据库只返回 code / cnt / amount，label 的中文名在 Service 里补
 * （状态码到中文的映射写在 Java 里，改文案不用动 SQL）。
 */
@Schema(description = "管理后台 - 数据统计公共对象")
public class StatsCommonVO {

    /**
     * 通用分组行
     *
     * code 一律用字符串：状态码是数字、月份是 "yyyy-MM"、渠道/业务员/供应商是 id，
     * 用一个 String 装下来，前端表格不用为每种分组写一套列定义。
     */
    @Schema(description = "统计 - 分组行")
    @Data
    public static class CodeCount {

        @Schema(description = "分组键（状态码 / 月份 / id）", example = "3")
        private String code;

        @Schema(description = "分组显示名（中文状态名 / 月份 / 名称）", example = "签约客户")
        private String label;

        @Schema(description = "条数", example = "8")
        private Long cnt;

        @Schema(description = "金额（该分组不一定有金额，没有时为 null）", example = "125000.00")
        private BigDecimal amount;
    }

    /**
     * 本期 vs 上期条数（客户新增环比）
     */
    @Schema(description = "统计 - 条数对比")
    @Data
    public static class CountPair {

        @Schema(description = "本期条数", example = "12")
        private Long currentCount;

        @Schema(description = "上期条数", example = "9")
        private Long previousCount;
    }

    /**
     * 收入 / 支出合计
     *
     * 一条 SQL 里用 SUM(CASE WHEN ...) 同时算出来，比查两次少一次往返，
     * 也保证两个数用的是**同一个**时间条件（分两条查询最容易一边改了另一边忘了改）。
     */
    @Schema(description = "统计 - 收支合计")
    @Data
    public static class AmountPair {

        @Schema(description = "收入合计", example = "125000.00")
        private BigDecimal revenue;

        @Schema(description = "支出合计", example = "82000.00")
        private BigDecimal cost;
    }

    /**
     * 本期 vs 上期金额（项目签约金额环比）
     *
     * 不复用 {@link AmountPair}：那个类的两个字段含义是收入/支出，
     * 借来装「本月/上月」会让读代码的人以为项目的 revenue 是营业收入。
     */
    @Schema(description = "统计 - 金额对比")
    @Data
    public static class AmountCompare {

        @Schema(description = "本期金额", example = "386000.00")
        private BigDecimal currentAmount;

        @Schema(description = "上期金额", example = "302000.00")
        private BigDecimal previousAmount;
    }

    /**
     * 设备总数 / 在线数
     */
    @Schema(description = "统计 - 设备在线")
    @Data
    public static class DeviceKpi {

        @Schema(description = "设备总数", example = "342")
        private Long deviceTotal;

        @Schema(description = "在线设备数（available = true）", example = "320")
        private Long deviceOnline;
    }

    /**
     * 区间内出库 / 入库总量（库存周转用）
     */
    @Schema(description = "统计 - 出入库量")
    @Data
    public static class FlowPair {

        @Schema(description = "出库总量", example = "1860")
        private Long outQty;

        @Schema(description = "入库总量", example = "2100")
        private Long inQty;
    }

    /**
     * 一个月的收支（工作台与财务统计页共用）
     */
    @Schema(description = "统计 - 月度收支")
    @Data
    public static class MonthFinance {

        @Schema(description = "账期 YYYY-MM", example = "yyyy-MM")
        private String period;

        @Schema(description = "当月收入", example = "125000.00")
        private BigDecimal revenue;

        @Schema(description = "当月支出", example = "82000.00")
        private BigDecimal cost;

        @Schema(description = "当月收支结余 = 收入 - 支出，可能为负", example = "43000.00")
        private BigDecimal grossProfit;
    }

    /**
     * 按仓库的库存统计
     */
    @Schema(description = "统计 - 仓库库存")
    @Data
    public static class WarehouseStat {

        @Schema(description = "仓库编号", example = "1")
        private Long warehouseId;

        @Schema(description = "仓库名称", example = "总仓")
        private String warehouseName;

        @Schema(description = "SKU 数（不同产品个数）", example = "128")
        private Long skuCount;

        @Schema(description = "库存总数量", example = "3620")
        private Long quantity;

        @Schema(description = "库存总价值（数量 × 加权成本价）", example = "286000.00")
        private BigDecimal amount;
    }

    /**
     * 滞销产品
     *
     * lastOutTime 为 null 表示「从来没有出过库」，这比「很久没出库」更严重，
     * 前端要单独提示，不能和「刚好 61 天」混在一起看。
     */
    @Schema(description = "统计 - 滞销产品")
    @Data
    public static class SlowMoving {

        @Schema(description = "产品编号", example = "1001")
        private Long productId;

        @Schema(description = "产品名称", example = "智能网关")
        private String productName;

        @Schema(description = "在库数量", example = "36")
        private Long quantity;

        @Schema(description = "占用资金", example = "10800.00")
        private BigDecimal amount;

        @Schema(description = "最近一次出库时间，null 表示从未出库")
        private LocalDateTime lastOutTime;

        @Schema(description = "距今天数，null 表示从未出库")
        private Long idleDays;
    }

}
