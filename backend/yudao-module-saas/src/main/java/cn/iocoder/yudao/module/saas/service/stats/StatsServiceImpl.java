/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCustomerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsDashboardRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsFinanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsPurchaseRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsQueryReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsStockRespVO;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.StatsMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.stats.StatsErrorCode.STATS_DATE_RANGE_INVALID;

/**
 * 数据统计 Service 实现
 *
 * 三条贯穿全文件的约定
 * ============================================================
 *
 * 1. 所有求和/计数都下推给数据库（StatsMapper 的原生 SQL），
 *    Java 侧只接收「每个分组一行」的聚合结果，绝不把明细捞到内存里 for 循环。
 *    客户上千、流水上万之后，内存里算一次要几百毫秒，SQL 里只要几毫秒。
 *
 * 2. 金额一律 BigDecimal，除法一律指定 scale + HALF_UP。
 *    不做 Math.max(0, ...)：毛利为负就是亏损，抹平成 0 等于骗老板。
 *
 * 3. 日期区间左闭右开 [start 00:00, end+1 00:00)。
 *    这是全文件唯一一处「日期换算」，五个统计页共用 {@link #resolveRange}，
 *    避免某一页偷偷用了 `<= endDate` 而漏掉当天最后一秒。
 */
@Service
@Validated
@Slf4j
public class StatsServiceImpl implements StatsService {

    /** 趋势图固定看 6 个自然月（含本月），再长就该去看财务月报了 */
    private static final int TREND_MONTHS = 6;

    /**
     * 「不限部门」哨兵值
     *
     * system_dept.id 从 100 起，永远不会是 0，所以 0 可以安全地表示「全公司」。
     * 用 0 而不是 null 是因为 SQL 里写的是 `(#{deptId} = 0 OR dept_id = #{deptId})`，
     * 传 null 时 `null = 0` 不成立，整个条件会失效。
     */
    private static final long DEPT_ALL = 0L;

    /** 滞销判定：超过 60 天没有出库流水 */
    private static final int SLOW_MOVING_DAYS = 60;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final DateTimeFormatter PERIOD_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    /** 状态码 → 中文。写在 Java 里而不是 SQL 的 CASE 里，改文案不用动 SQL */
    private static final Map<Integer, String> CUSTOMER_STATUS = Map.of(
            1, "资源客户", 2, "意向客户", 3, "签约客户", 4, "流失");
    private static final Map<Integer, String> PROJECT_STATUS = Map.of(
            1, "待开工", 2, "施工中", 3, "已完成", 4, "已作废");
    private static final Map<Integer, String> PURCHASE_STATUS = Map.of(
            1, "草稿", 2, "待审核", 3, "已审核", 4, "已入库", 5, "已取消");

    /** 已取消的采购单不进金额统计（单数统计仍然算，方便看取消率） */
    private static final String PURCHASE_STATUS_CANCELLED = "5";

    @Resource
    private StatsMapper statsMapper;

    // ==================== 一、工作台 ====================

    @Override
    public StatsDashboardRespVO getDashboard() {
        LocalDate today = LocalDate.now();
        LocalDate monthStartDate = today.withDayOfMonth(1);
        LocalDateTime monthStart = monthStartDate.atStartOfDay();
        LocalDateTime monthEnd = monthStartDate.plusMonths(1).atStartOfDay();

        StatsDashboardRespVO resp = new StatsDashboardRespVO();

        // 工作台也按当前用户部门收束：超管 0 = 全公司，普通角色只看本部门。
        // 统计接口只有 saas:stats:query 一个权限点，不能靠权限点区分谁能看全租户。
        long deptId = resolveQueryDeptId(null);

        // 钱：收入 / 成本 / 毛利 / 毛利率
        StatsCommonVO.AmountPair voucher = statsMapper.selectVoucherSummary(monthStart, monthEnd, deptId);
        BigDecimal revenue = money(nvl(voucher == null ? null : voucher.getRevenue()));
        BigDecimal cost = money(nvl(voucher == null ? null : voucher.getCost()));
        resp.setMonthRevenue(revenue);
        resp.setMonthCost(cost);
        // 毛利可能是负数：成本大于收入就是亏，如实返回
        resp.setMonthGrossProfit(money(revenue.subtract(cost)));
        resp.setMonthGrossRate(percent(revenue.subtract(cost), revenue));

        // 业务量
        resp.setMonthSigned(nvl(statsMapper.selectSignedCustomerCount(monthStart, monthEnd, deptId)));
        resp.setMonthProjects(nvl(statsMapper.selectNewProjectCount(monthStart, monthEnd, deptId)));

        // 待办（采购）
        resp.setPendingPurchase(nvl(statsMapper.selectPendingPurchaseCount(deptId)));

        // 资产与设备：stock_balance / iot_device 没有 dept_id 列，暂时只能按租户展示；
        // 补列前不在这里假装按门店收束（收错了比不收更难查）。
        resp.setStockValue(money(nvl(statsMapper.selectStockValue())));
        StatsCommonVO.DeviceKpi device = statsMapper.selectDeviceKpi();
        resp.setDeviceTotal(nvl(device == null ? null : device.getDeviceTotal()));
        resp.setDeviceOnline(nvl(device == null ? null : device.getDeviceOnline()));

        resp.setTrend(buildFinanceTrend(deptId));

        // 待处理售后放在最后查：这条 SQL 是唯一可能因为「表还没建」而失败的，
        // 万一失败把连接搞成异常状态，也不会连累前面已经算好的 10 个数字。
        resp.setPendingAftersale(safePendingAftersale(deptId));
        return resp;
    }

    /**
     * 待处理售后数 —— 查不到就返回 0
     *
     * 售后板块是并行开发的：表结构和状态码都在演进。这里用 try-catch 兜住：
     * 数据库报表/列不存在、状态码被改坏时记一条 warn（带上原因，排查时能一眼
     * 看出是表没建还是列改了），然后按 0 返回。
     *
     * 为什么不在启动时探测一次：表是随数据库迁移随时补上的，
     * 启动时没有不代表运行期没有，缓存一个「没有」反而会让上线后依然显示 0。
     *
     * 抓 Exception 而不是只抓 BadSqlGrammarException：表不存在在 PG 驱动里
     * 会包成 BadSqlGrammarException，但权限不足、连接池瞬时故障包的是别的东西，
     * 对一个「锦上添花」的待办数来说，任何异常都不值得把工作台打成 500。
     */
    private long safePendingAftersale(long deptId) {
        try {
            return nvl(statsMapper.selectPendingAftersaleCount(deptId));
        } catch (Exception ex) {
            log.warn("[getDashboard] 查询待处理售后失败，按 0 返回（售后表结构可能还在变）：{}", ex.getMessage());
            return 0L;
        }
    }

    // ==================== 二、客户统计 ====================

    @Override
    public StatsCustomerRespVO getCustomerStats(StatsQueryReqVO reqVO) {
        Range range = resolveRange(reqVO);

        List<StatsCommonVO.CodeCount> byStatus =
                statsMapper.selectCustomerGroupByStatus(range.start, range.end, range.deptId);
        List<StatsCommonVO.CodeCount> byChannel =
                statsMapper.selectCustomerGroupByChannel(range.start, range.end, range.deptId);
        List<StatsCommonVO.CodeCount> byOwner =
                statsMapper.selectCustomerGroupByOwner(range.start, range.end, range.deptId);

        fillStatusLabel(byStatus, CUSTOMER_STATUS);
        fillChannelLabel(byChannel);

        StatsCustomerRespVO resp = new StatsCustomerRespVO();
        resp.setTotal(sumCount(byStatus));
        resp.setByStatus(byStatus);
        resp.setByChannel(byChannel);
        resp.setByOwner(byOwner);

        // 环比固定看自然月：客户问的是「这个月比上个月多拉了多少人」，
        // 跟页面上选的时间段无关（选了 10-05~10-08 也还是比 10 月和 9 月）。
        StatsCommonVO.CountPair pair = statsMapper.selectCustomerNewPair(
                range.monthStart, range.nextMonthStart, range.prevMonthStart, range.deptId);
        long monthNew = nvl(pair == null ? null : pair.getCurrentCount());
        long lastMonthNew = nvl(pair == null ? null : pair.getPreviousCount());
        resp.setMonthNew(monthNew);
        resp.setLastMonthNew(lastMonthNew);
        resp.setNewGrowthRate(growthRate(BigDecimal.valueOf(monthNew), BigDecimal.valueOf(lastMonthNew)));
        return resp;
    }

    // ==================== 三、项目统计 ====================

    @Override
    public StatsProjectRespVO getProjectStats(StatsQueryReqVO reqVO) {
        Range range = resolveRange(reqVO);

        List<StatsCommonVO.CodeCount> byStatus =
                statsMapper.selectProjectGroupByStatus(range.start, range.end, range.deptId);
        List<StatsCommonVO.CodeCount> byDept =
                statsMapper.selectProjectGroupByDept(range.start, range.end, range.deptId);

        fillStatusLabel(byStatus, PROJECT_STATUS);

        StatsProjectRespVO resp = new StatsProjectRespVO();
        resp.setTotal(sumCount(byStatus));
        resp.setByStatus(byStatus);
        resp.setByDept(byDept);

        StatsCommonVO.AmountCompare compare = statsMapper.selectProjectAmountCompare(
                range.monthStart, range.nextMonthStart, range.prevMonthStart, range.deptId);
        BigDecimal monthAmount = money(nvl(compare == null ? null : compare.getCurrentAmount()));
        BigDecimal lastMonthAmount = money(nvl(compare == null ? null : compare.getPreviousAmount()));
        resp.setMonthAmount(monthAmount);
        resp.setLastMonthAmount(lastMonthAmount);
        resp.setMonthGrowthRate(growthRate(monthAmount, lastMonthAmount));
        return resp;
    }

    // ==================== 四、采购统计 ====================

    @Override
    public StatsPurchaseRespVO getPurchaseStats(StatsQueryReqVO reqVO) {
        Range range = resolveRange(reqVO);

        List<StatsCommonVO.CodeCount> byStatus =
                statsMapper.selectPurchaseGroupByStatus(range.start, range.end, range.deptId);
        fillStatusLabel(byStatus, PURCHASE_STATUS);

        StatsPurchaseRespVO resp = new StatsPurchaseRespVO();
        resp.setTotal(sumCount(byStatus));
        // 总额剔掉已取消：取消的单没花过钱，算进去会让采购支出虚高
        resp.setTotalAmount(sumAmountExcept(byStatus, PURCHASE_STATUS_CANCELLED));
        resp.setByStatus(byStatus);
        resp.setTopSuppliers(statsMapper.selectPurchaseTopSupplier(range.start, range.end, range.deptId));
        resp.setMonthlyTrend(buildPurchaseTrend(range));
        return resp;
    }

    /**
     * 近 6 个月采购金额，缺月补 0
     *
     * SQL 只返回有单据的月份，这里按「连续 6 个自然月」铺平 ——
     * 只画有数据的点会让折线图在没采购的月份直接连过去，
     * 看起来像那两个月也有采购额。
     */
    private List<StatsCommonVO.CodeCount> buildPurchaseTrend(Range range) {
        List<String> periods = lastPeriods(TREND_MONTHS);
        LocalDateTime start = YearMonth.now().minusMonths(TREND_MONTHS - 1L).atDay(1).atStartOfDay();
        LocalDateTime end = YearMonth.now().plusMonths(1).atDay(1).atStartOfDay();

        List<StatsCommonVO.CodeCount> rows =
                statsMapper.selectPurchaseMonthTrend(start, end, range.deptId);
        Map<String, StatsCommonVO.CodeCount> byPeriod = new HashMap<>();
        for (StatsCommonVO.CodeCount row : rows) {
            byPeriod.put(row.getCode(), row);
        }

        List<StatsCommonVO.CodeCount> result = new ArrayList<>(periods.size());
        for (String period : periods) {
            StatsCommonVO.CodeCount row = byPeriod.get(period);
            if (row == null) {
                row = new StatsCommonVO.CodeCount();
                row.setCode(period);
                row.setCnt(0L);
                row.setAmount(BigDecimal.ZERO);
            }
            row.setAmount(money(nvl(row.getAmount())));
            row.setLabel(periodLabel(period));
            result.add(row);
        }
        return result;
    }

    // ==================== 五、库存统计 ====================

    @Override
    public StatsStockRespVO getStockStats(StatsQueryReqVO reqVO) {
        Range range = resolveRange(reqVO);

        // 按仓库的库存是「此刻」的快照，不看日期区间；区间只影响滞销和周转
        List<StatsCommonVO.WarehouseStat> byWarehouse =
                statsMapper.selectStockGroupByWarehouse(range.deptId);

        long totalQuantity = 0L;
        BigDecimal totalValue = BigDecimal.ZERO;
        for (StatsCommonVO.WarehouseStat row : byWarehouse) {
            totalQuantity += nvl(row.getQuantity());
            totalValue = totalValue.add(nvl(row.getAmount()));
        }

        StatsStockRespVO resp = new StatsStockRespVO();
        resp.setByWarehouse(byWarehouse);
        resp.setSkuCount(nvl(statsMapper.selectStockSkuCount(range.deptId)));
        resp.setTotalQuantity(totalQuantity);
        resp.setTotalValue(money(totalValue));

        // 滞销：以「区间结束日」为基准往前推 60 天。
        // 用区间结束日而不是今天 —— 用户在翻 9 月的报表时，看到的是「9 月底那天的滞销」。
        LocalDateTime threshold = range.endDate.minusDays(SLOW_MOVING_DAYS).atStartOfDay();
        List<StatsCommonVO.SlowMoving> slowMoving = statsMapper.selectStockSlowMoving(threshold, range.deptId);
        fillIdleDays(slowMoving, range.endDate);
        resp.setSlowMoving(slowMoving);
        resp.setSlowMovingDays(SLOW_MOVING_DAYS);

        fillTurnover(resp, range, totalQuantity);
        return resp;
    }

    /**
     * 库存周转
     *
     * 出库总量 / 平均库存量，其中：
     *   期末库存 = 当前在库（stock_balance 的时点值）
     *   期初库存 = 期末 - 本期入库 + 本期出库   ← 恒等式，不需要历史快照表
     *   平均库存 = (期初 + 期末) / 2
     *
     * 这是财务上常用的近似算法（没有逐日库存快照时只能这样），
     * 所以页面上会把口径文案一起返回，避免用户拿它跟手工算的数对不上。
     */
    private void fillTurnover(StatsStockRespVO resp, Range range, long endQuantity) {
        StatsCommonVO.FlowPair flow = statsMapper.selectStockFlowPair(range.start, range.end, range.deptId);
        long outQty = nvl(flow == null ? null : flow.getOutQty());
        long inQty = nvl(flow == null ? null : flow.getInQty());

        long startQuantity = endQuantity - inQty + outQty;
        BigDecimal avg = BigDecimal.valueOf(startQuantity + endQuantity)
                .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);

        resp.setMonthOutQuantity(outQty);
        resp.setAvgQuantity(avg);
        resp.setTurnoverNote("平均库存 =（期初 " + startQuantity + " + 期末 " + endQuantity
                + "）/ 2；期初由「期末 - 本期入库 + 本期出库」反推，不依赖历史库存快照");

        if (avg.signum() <= 0) {
            // 平均库存为 0（或数据异常导致为负）时不算周转：除以 0 没有业务含义
            resp.setTurnoverRate(BigDecimal.ZERO);
            return;
        }
        resp.setTurnoverRate(BigDecimal.valueOf(outQty).divide(avg, 2, RoundingMode.HALF_UP));
    }

    /**
     * 滞销天数
     *
     * 从未出库过（lastOutTime 为 null）时保持 null，前端显示「从未出库」——
     * 这比「999 天」更能说明问题，也不该参与「61 天」这种排序直觉。
     */
    private void fillIdleDays(List<StatsCommonVO.SlowMoving> rows, LocalDate baseDate) {
        if (rows == null) {
            return;
        }
        for (StatsCommonVO.SlowMoving row : rows) {
            row.setAmount(money(nvl(row.getAmount())));
            if (row.getLastOutTime() != null) {
                long days = ChronoUnit.DAYS.between(row.getLastOutTime().toLocalDate(), baseDate);
                row.setIdleDays(Math.max(days, 0L));
            }
        }
    }

    // ==================== 六、财务统计 ====================

    @Override
    public StatsFinanceRespVO getFinanceStats(StatsQueryReqVO reqVO) {
        // deptId 的收束统一在 resolveRange 里做：不传或传 0 都不再等于全公司
        Range range = resolveRange(reqVO);

        StatsCommonVO.AmountPair voucher = statsMapper.selectVoucherSummary(range.start, range.end, range.deptId);
        BigDecimal revenue = money(nvl(voucher == null ? null : voucher.getRevenue()));
        BigDecimal cost = money(nvl(voucher == null ? null : voucher.getCost()));

        StatsFinanceRespVO resp = new StatsFinanceRespVO();
        resp.setRevenue(revenue);
        resp.setCost(cost);
        resp.setGrossProfit(money(revenue.subtract(cost)));
        resp.setGrossRate(percent(revenue.subtract(cost), revenue));
        resp.setTrend(buildFinanceTrend(range.deptId));
        resp.setByCategory(statsMapper.selectFinanceGroupByCategory(range.start, range.end, range.deptId));
        return resp;
    }

    /**
     * 近 6 个月收支趋势，缺月补 0
     */
    /** 近 6 个月收支趋势；deptId = 0 表示全公司（工作台），否则只算该门店 */
    private List<StatsCommonVO.MonthFinance> buildFinanceTrend(long deptId) {
        List<String> periods = lastPeriods(TREND_MONTHS);
        LocalDateTime start = YearMonth.now().minusMonths(TREND_MONTHS - 1L).atDay(1).atStartOfDay();
        LocalDateTime end = YearMonth.now().plusMonths(1).atDay(1).atStartOfDay();

        List<StatsCommonVO.MonthFinance> rows = statsMapper.selectVoucherMonthTrend(start, end, deptId);
        Map<String, StatsCommonVO.MonthFinance> byPeriod = new HashMap<>();
        if (rows != null) {
            for (StatsCommonVO.MonthFinance row : rows) {
                byPeriod.put(row.getPeriod(), row);
            }
        }

        List<StatsCommonVO.MonthFinance> result = new ArrayList<>(periods.size());
        for (String period : periods) {
            StatsCommonVO.MonthFinance row = byPeriod.get(period);
            if (row == null) {
                row = new StatsCommonVO.MonthFinance();
                row.setPeriod(period);
                row.setRevenue(BigDecimal.ZERO);
                row.setCost(BigDecimal.ZERO);
            }
            BigDecimal monthRevenue = money(nvl(row.getRevenue()));
            BigDecimal monthCost = money(nvl(row.getCost()));
            row.setRevenue(monthRevenue);
            row.setCost(monthCost);
            row.setGrossProfit(money(monthRevenue.subtract(monthCost)));
            result.add(row);
        }
        return result;
    }

    // ==================== 公共小工具 ====================

    /**
     * 日期区间归一化
     *
     * 不传就用本月（1 号~今天）；传了就必须 startDate &lt;= endDate。
     * 反过来传不报错才是最坏的结果 —— 会静默返回一堆 0，用户以为生意黄了。
     */
    private Range resolveRange(StatsQueryReqVO reqVO) {
        LocalDate today = LocalDate.now();
        StatsQueryReqVO query = reqVO == null ? new StatsQueryReqVO() : reqVO;
        LocalDate startDate = query.getStartDate() == null ? today.withDayOfMonth(1) : query.getStartDate();
        LocalDate endDate = query.getEndDate() == null ? today : query.getEndDate();
        if (startDate.isAfter(endDate)) {
            throw exception(STATS_DATE_RANGE_INVALID);
        }

        Range range = new Range();
        range.startDate = startDate;
        range.endDate = endDate;
        range.start = startDate.atStartOfDay();
        // 左闭右开：结束日 23:59:59 的数据必须算进来
        range.end = endDate.plusDays(1).atStartOfDay();
        range.monthStart = today.withDayOfMonth(1).atStartOfDay();
        range.nextMonthStart = today.withDayOfMonth(1).plusMonths(1).atStartOfDay();
        range.prevMonthStart = today.withDayOfMonth(1).minusMonths(1).atStartOfDay();
        range.deptId = resolveQueryDeptId(query.getDeptId());
        return range;
    }

    /**
     * 统计查询的部门收束
     *
     * <p>0 是 SQL 里的「全公司」哨兵，所以普通用户传 0 绝不能直接透传：
     * 前端改一个参数就能看到全租户数据。这里统一走 DeptScopeUtils：
     * 超管保留 0；普通用户无论传 null、0 还是范围外部门，都收束到本部门。
     * 未挂部门的普通账号返回 -1（system_dept.id 从 100 起），SQL 恒空，
     * 避免 resolveScopeDeptId 的「放行」分支在统计里变成全量。
     */
    private long resolveQueryDeptId(Long requestedDeptId) {
        if (DeptScopeUtils.isSuperAdmin()) {
            return requestedDeptId == null ? DEPT_ALL : requestedDeptId;
        }
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (ownDeptId == null) {
            return -1L;
        }
        Long scoped = DeptScopeUtils.resolveScopeDeptId(requestedDeptId);
        return scoped == null ? ownDeptId : scoped;
    }

    /** 近 N 个自然月的账期字符串（从早到晚），如 [yyyy-MM, ..., yyyy-MM] */
    private List<String> lastPeriods(int months) {
        YearMonth current = YearMonth.now();
        List<String> periods = new ArrayList<>(months);
        for (int i = months - 1; i >= 0; i--) {
            periods.add(current.minusMonths(i).format(PERIOD_FMT));
        }
        return periods;
    }

    /** "yyyy-MM" → "10月"；跨年时带上年份，否则 1 月的图上会出现两个「10月」 */
    private String periodLabel(String period) {
        if (period == null || period.length() < 7) {
            return period;
        }
        String month = period.substring(5, 7);
        String year = period.substring(0, 4);
        int monthValue = Integer.parseInt(month);
        return YearMonth.now().getYear() == Integer.parseInt(year)
                ? monthValue + "月"
                : year + "/" + monthValue;
    }

    private void fillStatusLabel(List<StatsCommonVO.CodeCount> rows, Map<Integer, String> labels) {
        if (rows == null) {
            return;
        }
        for (StatsCommonVO.CodeCount row : rows) {
            row.setLabel(labels.getOrDefault(parseInt(row.getCode()), "未知(" + row.getCode() + ")"));
        }
    }

    /**
     * 渠道标签
     *
     * 项目里没有渠道主数据表（channel_id 指向外部系统），所以只能显示「渠道 #id」。
     * channel_id 为空说明录客户时没选渠道 —— 这本身就值得被看见，单独给它一个名字。
     */
    private void fillChannelLabel(List<StatsCommonVO.CodeCount> rows) {
        if (rows == null) {
            return;
        }
        for (StatsCommonVO.CodeCount row : rows) {
            row.setLabel(row.getCode() == null ? "未填渠道" : "渠道 #" + row.getCode());
        }
    }

    private static Integer parseInt(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static long sumCount(List<StatsCommonVO.CodeCount> rows) {
        if (rows == null) {
            return 0L;
        }
        long total = 0L;
        for (StatsCommonVO.CodeCount row : rows) {
            total += nvl(row.getCnt());
        }
        return total;
    }

    /** 金额合计，跳过指定分组键（采购统计剔掉已取消） */
    private static BigDecimal sumAmountExcept(List<StatsCommonVO.CodeCount> rows, String skipCode) {
        if (rows == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (StatsCommonVO.CodeCount row : rows) {
            if (skipCode != null && skipCode.equals(row.getCode())) {
                continue;
            }
            total = total.add(nvl(row.getAmount()));
        }
        return money(total);
    }

    /**
     * 百分比（保留 1 位小数）
     *
     * 分母为 0 时返回 0.0 而不是 null：工作台的毛利率必须是非 null，
     * 前端图表的 null 会断线，0 只是显示 0%。
     */
    private static BigDecimal percent(BigDecimal part, BigDecimal total) {
        if (total == null || total.signum() == 0 || part == null) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return part.multiply(HUNDRED).divide(total, 1, RoundingMode.HALF_UP);
    }

    /**
     * 环比增长率（百分比，保留 1 位）
     *
     * 上期为 0 时返回 null：从 0 涨到 100 的增长率在数学上是无穷大，
     * 返回 100%（或任何数字）都是编的。前端把 null 显示成「—」，
     * 这比给个假数字更诚实。
     */
    private static BigDecimal growthRate(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous).multiply(HUNDRED).divide(previous, 1, RoundingMode.HALF_UP);
    }

    /** 金额统一 2 位小数 */
    private static BigDecimal money(BigDecimal value) {
        return nvl(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static long nvl(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 一次请求的日期/门店上下文
     *
     * 用可变字段而不是 record：这个类只在 resolveRange 里造一次，
     * record 的 9 个构造参数会让调用处变成一堵墙。
     */
    private static final class Range {
        /** 用户选的开始日（含） */
        private LocalDate startDate;
        /** 用户选的结束日（含） */
        private LocalDate endDate;
        /** 查询下界 = startDate 00:00:00 */
        private LocalDateTime start;
        /** 查询上界 = endDate + 1 天 00:00:00 */
        private LocalDateTime end;
        /** 本月 1 号 00:00（自然月环比用） */
        private LocalDateTime monthStart;
        /** 下月 1 号 00:00 */
        private LocalDateTime nextMonthStart;
        /** 上月 1 号 00:00 */
        private LocalDateTime prevMonthStart;
        /** 门店编号，0 表示全部 */
        private long deptId;
    }

}
