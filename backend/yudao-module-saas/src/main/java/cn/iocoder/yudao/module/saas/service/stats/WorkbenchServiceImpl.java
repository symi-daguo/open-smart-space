/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberTaskRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberWorkloadRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCategoryDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRowVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCalendarRespVO;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchCalendarMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * 工作台合并视图 Service 实现
 *
 * 三条贯穿全文件的约定（与 StatsServiceImpl 一致，不重复造口径）：
 *   1. 聚合全部下推给 SQL，Java 只做补零、算百分比、拼文案
 *   2. 金额一律 BigDecimal，除法指定 scale + HALF_UP
 *   3. 算不出来的块返回 null，绝不返回 0 —— 0 是「确实是零」，null 是「没有数据源」
 */
@Service
@Validated
@Slf4j
public class WorkbenchServiceImpl implements WorkbenchService {

    /** 趋势固定看 30 天（含今天） */
    private static final int TREND_DAYS = 30;
    /** 品类占比窗口：近 90 天创建的已签约方案 */
    private static final int CATEGORY_DAYS = 90;
    /** 告警最多 5 条 */
    private static final int ALERT_LIMIT = 5;
    /** 超时工单的 SLA（小时），与售后统计的 slaHours 保持一致 */
    private static final int SLA_HOURS = 72;
    /** 签约超过多少天未回齐款算告警 */
    private static final int UNPAID_DAYS = 30;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Resource
    private WorkbenchMapper workbenchMapper;
    @Resource
    private WorkbenchCalendarMapper workbenchCalendarMapper;

    @Override
    public StatsWorkbenchRespVO getWorkbench() {
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDateTime yesterdayStart = today.minusDays(1).atStartOfDay();
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
        LocalDateTime nextMonthStart = today.withDayOfMonth(1).plusMonths(1).atStartOfDay();

        // 范围在入口解析一次，透传给各聚合 SQL；deptIds=null = 超管不限；
        // selfOnly=true 时按 ownerId 收窄归属人，无归属人列的指标在 Service 层安全返回空/0。
        Scope scope = resolveScope();

        StatsWorkbenchRespVO resp = new StatsWorkbenchRespVO();
        resp.setToday(buildToday(yesterdayStart, todayStart, tomorrowStart, scope));
        resp.setMonth(buildMonth(monthStart, nextMonthStart, scope));
        resp.setPipeline(buildPipeline(scope));
        resp.setTrend(buildTrend(today, scope));
        resp.setCategory(buildCategory(today, scope));
        resp.setProjects(buildProjects(scope));
        resp.setAlerts(buildAlerts(scope));
        resp.setCurrentProject(buildCurrentProject(scope));
        // 未挂部门账号：工作台只按 dept 0 子树收束，不报 500，同时给一条可读配置提示
        if (SecurityFrameworkUtils.getLoginUserDeptId() == null && !DeptScopeUtils.isSuperAdmin()) {
            resp.setWarning("当前账号未分配所属部门，仅能看到未归属部门的数据。请联系管理员在「组织架构 → 用户管理」中为你配置所属门店。");
        }
        return resp;
    }

    /** 工作台聚合查询的范围描述符：部门列表 / 归属人 / 是否仅本人 */
    private record Scope(List<Long> deptIds, Long ownerId, boolean selfOnly) {
    }

    private static Scope resolveScope() {
        DeptScopeUtils.RawScope raw = DeptScopeUtils.resolveRawScope();
        return new Scope(raw.deptIds(), raw.ownerId(), raw.selfOnly());
    }

    // ==================== 一、今日 ====================

    private StatsWorkbenchRespVO.Today buildToday(LocalDateTime yesterdayStart,
                                                 LocalDateTime todayStart,
                                                 LocalDateTime tomorrowStart,
                                                 Scope scope) {
        StatsWorkbenchRespVO.Today today = new StatsWorkbenchRespVO.Today();

        StatsCommonVO.CountPair customers =
                workbenchMapper.selectCustomerDayPair(yesterdayStart, todayStart, tomorrowStart,
                        scope.deptIds, scope.selfOnly, scope.ownerId);
        long newCustomers = nvl(customers == null ? null : customers.getCurrentCount());
        long prevCustomers = nvl(customers == null ? null : customers.getPreviousCount());
        today.setNewCustomers(newCustomers);
        today.setNewCustomersPrev(prevCustomers);
        today.setNewCustomerRate(growthRate(BigDecimal.valueOf(newCustomers), BigDecimal.valueOf(prevCustomers)));

        StatsCommonVO.AmountCompare deal =
                workbenchMapper.selectSignAmountDayPair(yesterdayStart, todayStart, tomorrowStart,
                        scope.deptIds, scope.selfOnly, scope.ownerId);
        BigDecimal dealAmount = money(deal == null ? null : deal.getCurrentAmount());
        BigDecimal dealPrev = money(deal == null ? null : deal.getPreviousAmount());
        today.setDealAmount(dealAmount);
        today.setDealAmountPrev(dealPrev);
        today.setDealAmountRate(growthRate(dealAmount, dealPrev));

        // 回款来自 fin_voucher，无归属人列：SELF 范围安全默认 0，不退化部门
        StatsCommonVO.AmountCompare receipt = scope.selfOnly()
                ? null
                : workbenchMapper.selectReceiptDayPair(yesterdayStart, todayStart, tomorrowStart, scope.deptIds);
        BigDecimal receiptAmount = money(receipt == null ? null : receipt.getCurrentAmount());
        BigDecimal receiptPrev = money(receipt == null ? null : receipt.getPreviousAmount());
        today.setReceiptAmount(receiptAmount);
        today.setReceiptAmountPrev(receiptPrev);
        today.setReceiptRate(growthRate(receiptAmount, receiptPrev));

        StatsCommonVO.CountPair tickets =
                workbenchMapper.selectTicketDayPair(yesterdayStart, todayStart, tomorrowStart,
                        scope.deptIds, scope.selfOnly, scope.ownerId);
        long newTickets = nvl(tickets == null ? null : tickets.getCurrentCount());
        long prevTickets = nvl(tickets == null ? null : tickets.getPreviousCount());
        today.setNewTickets(newTickets);
        today.setNewTicketsPrev(prevTickets);
        today.setNewTicketRate(growthRate(BigDecimal.valueOf(newTickets), BigDecimal.valueOf(prevTickets)));
        return today;
    }

    // ==================== 二、本月 ====================

    private StatsWorkbenchRespVO.Month buildMonth(LocalDateTime monthStart, LocalDateTime nextMonthStart,
                                                  Scope scope) {
        StatsWorkbenchRespVO.Month month = new StatsWorkbenchRespVO.Month();
        month.setSignAmount(money(workbenchMapper.selectMonthSignAmount(monthStart, nextMonthStart,
                scope.deptIds, scope.selfOnly, scope.ownerId)));
        month.setReceiptAmount(scope.selfOnly() ? BigDecimal.ZERO
                : money(workbenchMapper.selectMonthReceipt(monthStart, nextMonthStart, scope.deptIds)));
        // 目标完成率：库里没有销售目标表，算不出来就明确给 null + 原因，
        // 前端显示「—」。编一个分母（比如「上月实际 × 1.2」）比不显示危害大得多。
        month.setTargetRate(null);
        month.setTargetNote("系统没有配置销售目标，暂无法计算完成率");

        // 毛利率：成本为 0 时不编数（常见于产品没维护成本价，会显示 100% 假象）。
        // 方案/明细无归属人列，SELF 安全默认空，不退化部门。
        StatsCommonVO.AmountPair rc = scope.selfOnly()
                ? null
                : workbenchMapper.selectMonthRevenueCost(monthStart, nextMonthStart, scope.deptIds);
        BigDecimal revenue = rc == null ? BigDecimal.ZERO : nvl(rc.getRevenue());
        BigDecimal cost = rc == null ? BigDecimal.ZERO : nvl(rc.getCost());
        if (revenue.signum() <= 0) {
            month.setGrossMarginRate(null);
            month.setGrossMarginNote("本月没有已签约方案，算不出毛利率");
        } else if (cost.signum() <= 0) {
            month.setGrossMarginRate(null);
            month.setGrossMarginNote("方案里的产品没有维护成本价，按现价算不出毛利");
        } else {
            BigDecimal rate = revenue.subtract(cost)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(revenue, 1, RoundingMode.HALF_UP);
            month.setGrossMarginRate(rate);
            month.setGrossMarginNote("按产品当前成本价估算；改成本价后历史毛利会跟着变");
        }

        month.setSignedCustomers(scope.selfOnly() ? 0L
                : nvlLong(workbenchMapper.selectSignedCustomerCount(scope.deptIds)));
        month.setTeamMembers(scope.selfOnly() ? 0L
                : nvlLong(workbenchMapper.selectTeamMemberCount(scope.deptIds)));
        return month;
    }

    // ==================== 三、待办 ====================

    private StatsWorkbenchRespVO.Pipeline buildPipeline(Scope scope) {
        StatsWorkbenchRespVO.Pipeline pipeline = workbenchMapper.selectPipeline(
                scope.deptIds, scope.selfOnly, scope.ownerId);
        if (pipeline == null) {
            // 理论上 COUNT 一定有一行；真拿到 null 说明 SQL 被改坏了，
            // 这时候给 0 会让人以为「没有待办」，给 null 前端会显示「—」，
            // 明显更容易被发现。
            return null;
        }
        pipeline.setFollowCustomers(nvl(pipeline.getFollowCustomers()));
        pipeline.setPendingTickets(nvl(pipeline.getPendingTickets()));
        pipeline.setPendingStockOut(nvl(pipeline.getPendingStockOut()));
        pipeline.setPendingPurchaseArrival(nvl(pipeline.getPendingPurchaseArrival()));
        pipeline.setUnsignedProjects(nvl(pipeline.getUnsignedProjects()));
        return pipeline;
    }

    // ==================== 四、近 30 天趋势 ====================

    /**
     * 近 30 天每日营收 / 回款，缺日补 0
     *
     * 只画有数据的点会让折线在没营业的日期直接连过去，看起来像那天也有收入。
     */
    private List<StatsWorkbenchRespVO.TrendPoint> buildTrend(LocalDate today, Scope scope) {
        LocalDate startDate = today.minusDays(TREND_DAYS - 1L);
        List<StatsWorkbenchRespVO.TrendPoint> rows = scope.selfOnly()
                ? null
                : workbenchMapper.selectDailyTrend(
                startDate.atStartOfDay(), today.plusDays(1).atStartOfDay(), scope.deptIds);

        Map<String, StatsWorkbenchRespVO.TrendPoint> byDate = new HashMap<>();
        if (rows != null) {
            for (StatsWorkbenchRespVO.TrendPoint row : rows) {
                byDate.put(row.getDate(), row);
            }
        }

        List<StatsWorkbenchRespVO.TrendPoint> result = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            String date = startDate.plusDays(i).format(DAY_FMT);
            StatsWorkbenchRespVO.TrendPoint row = byDate.get(date);
            if (row == null) {
                row = new StatsWorkbenchRespVO.TrendPoint();
                row.setDate(date);
            }
            row.setRevenue(money(row.getRevenue()));
            row.setReceipt(money(row.getReceipt()));
            result.add(row);
        }
        return result;
    }

    // ==================== 五、品类占比 ====================

    private List<StatsWorkbenchRespVO.CategorySlice> buildCategory(LocalDate today, Scope scope) {
        List<StatsWorkbenchRespVO.CategorySlice> rows = scope.selfOnly()
                ? null
                : workbenchMapper.selectCategoryShare(
                today.minusDays(CATEGORY_DAYS).atStartOfDay(), scope.deptIds);
        if (rows == null) {
            return new ArrayList<>();
        }
        for (StatsWorkbenchRespVO.CategorySlice row : rows) {
            row.setAmount(money(row.getAmount()));
        }
        return rows;
    }

    // ==================== 六、在建项目 ====================

    /**
     * 在建项目 Top 10
     *
     * 进度 = 已完成任务数 / 总任务数 × 100，向下取整：
     * 99.6% 显示 99 而不是 100，避免「还有一单没收尾却显示 100%」。
     * 任务表里没有行（老项目没铺矩阵）时进度给 0，不是 null ——
     * 前端进度条拿到 null 会整条不渲染，看起来像坏了。
     */
    private List<StatsWorkbenchRespVO.ProjectRow> buildProjects(Scope scope) {
        List<StatsWorkbenchRowVO.ProjectTop> rows = workbenchMapper.selectBuildingProjects(
                scope.deptIds, scope.selfOnly, scope.ownerId);
        List<StatsWorkbenchRespVO.ProjectRow> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (StatsWorkbenchRowVO.ProjectTop row : rows) {
            StatsWorkbenchRespVO.ProjectRow vo = new StatsWorkbenchRespVO.ProjectRow();
            vo.setId(row.getId());
            vo.setName(row.getName());
            vo.setCustomerName(row.getCustomerName());
            vo.setStatus(row.getStatus());
            vo.setAmount(money(row.getAmount()));
            vo.setProgress(calcProgress(nvl(row.getTaskDone()), nvl(row.getTaskTotal())));
            result.add(vo);
        }
        return result;
    }

    // ==================== 六、当前项目主卡 ====================

    @Override
    public StatsWorkbenchRespVO.CurrentProject getCurrentProject() {
        return buildCurrentProject(resolveScope());
    }

    /**
     * 首屏当前项目
     *
     * 选取规则（与 mapper SQL 排序一致）：
     *   1. 当前登录人作为 managerId 的在建项目优先；
     *   2. 否则取数据范围内 planEndDate 最近的在建项目（无日期排最后）；
     *   3. 都没有返回 null，不伪造。
     * 进度复用 prj_task：已完成（status >= 2）/ 总数，向下取整；
     * nextTask 取第一个未完成（status < 2）任务，按 stageSort、actionSort 升序。
     */
    private StatsWorkbenchRespVO.CurrentProject buildCurrentProject(Scope scope) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        StatsWorkbenchRowVO.CurrentProjectRow mine = null;
        if (userId != null) {
            mine = workbenchMapper.selectMyBuildingProject(userId, scope.deptIds);
        }
        // SELF 范围只看本人负责的在建项目，不兜底取范围内他人项目
        StatsWorkbenchRowVO.CurrentProjectRow any = scope.selfOnly()
                ? null
                : workbenchMapper.selectAnyBuildingProject(scope.deptIds);
        StatsWorkbenchRowVO.CurrentProjectRow row = chooseCurrentProject(mine, any);
        if (row == null) {
            return null;
        }

        StatsWorkbenchRowVO.TaskCountRow count = workbenchMapper.selectTaskSummary(row.getId(), scope.deptIds);
        long total = count == null ? 0L : nvl(count.getTaskTotal());
        long finished = count == null ? 0L : nvl(count.getTaskDone());

        StatsWorkbenchRespVO.CurrentProject vo = new StatsWorkbenchRespVO.CurrentProject();
        vo.setId(row.getId());
        vo.setName(row.getName());
        vo.setProjectNo(row.getProjectNo());
        vo.setCustomerId(row.getCustomerId());
        vo.setCustomerName(row.getCustomerName());
        vo.setManagerId(row.getManagerId());
        vo.setManagerName(row.getManagerName());
        vo.setStartDate(row.getStartDate());
        vo.setPlanEndDate(row.getPlanEndDate());
        vo.setStatus(row.getStatus());
        vo.setTasksTotal(total);
        vo.setTasksFinished(finished);
        vo.setProgress(calcProgress(finished, total));
        vo.setNextTask(toNextTask(pickNextTask(workbenchMapper.selectNextTasks(row.getId(), scope.deptIds))));
        // 当前没有真实方案 / 3D 缩略图资源，封面给 null：前端画程序化线稿，不接外部图库。
        vo.setCoverUrl(null);
        return vo;
    }

    /**
     * 选取规则：本人负责的在建项目优先；都没有返回 null。
     * 交付日最近的排序由 mapper SQL（plan_end_date ASC NULLS LAST）保证。
     */
    static StatsWorkbenchRowVO.CurrentProjectRow chooseCurrentProject(
            StatsWorkbenchRowVO.CurrentProjectRow mine, StatsWorkbenchRowVO.CurrentProjectRow any) {
        return mine != null ? mine : any;
    }

    /** 进度：已完成 / 总数 × 100，向下取整；无任务返回 0 */
    static int calcProgress(long done, long total) {
        if (total <= 0) {
            return 0;
        }
        long safeDone = Math.min(done, total);
        return (int) (safeDone * 100 / total);
    }

    /** 取第一个未完成任务：按 stageSort、actionSort 升序；无任务返回 null */
    static StatsWorkbenchRowVO.NextTaskRow pickNextTask(List<StatsWorkbenchRowVO.NextTaskRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        return rows.stream()
                .min(Comparator
                        .comparing(StatsWorkbenchRowVO.NextTaskRow::getStageSort,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(StatsWorkbenchRowVO.NextTaskRow::getActionSort,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .orElse(null);
    }

    private StatsWorkbenchRespVO.NextTask toNextTask(StatsWorkbenchRowVO.NextTaskRow row) {
        if (row == null) {
            return null;
        }
        StatsWorkbenchRespVO.NextTask vo = new StatsWorkbenchRespVO.NextTask();
        vo.setId(row.getId());
        vo.setStageName(row.getStageName());
        vo.setStageSort(row.getStageSort());
        vo.setAction(row.getAction());
        vo.setActionSort(row.getActionSort());
        vo.setStatus(row.getStatus());
        vo.setOwnerId(row.getOwnerId());
        vo.setStartTime(row.getStartTime());
        vo.setEndTime(row.getEndTime());
        return vo;
    }

    // ==================== 七、成员工作量 ====================

    @Override
    public List<MemberWorkloadRespVO> getMemberWorkload() {
        Scope scope = resolveScope();
        List<StatsWorkbenchRowVO.WorkloadTaskRow> taskRows = workbenchMapper.selectWorkloadTasks(
                scope.deptIds, scope.selfOnly, scope.ownerId);
        List<StatsWorkbenchRowVO.WorkloadProjectRow> projectRows = workbenchMapper.selectManagingProjects(
                scope.deptIds, scope.selfOnly, scope.ownerId);

        Map<Long, StatsWorkbenchRowVO.WorkloadProjectRow> projectMap = new HashMap<>();
        if (projectRows != null) {
            for (StatsWorkbenchRowVO.WorkloadProjectRow row : projectRows) {
                projectMap.put(row.getManagerId(), row);
            }
        }

        Map<Long, StatsWorkbenchRowVO.WorkloadTaskRow> taskMap = new HashMap<>();
        List<Long> userIds = new ArrayList<>();
        if (taskRows != null) {
            for (StatsWorkbenchRowVO.WorkloadTaskRow row : taskRows) {
                taskMap.put(row.getOwnerId(), row);
                userIds.add(row.getOwnerId());
            }
        }
        if (projectRows != null) {
            for (StatsWorkbenchRowVO.WorkloadProjectRow row : projectRows) {
                if (!taskMap.containsKey(row.getManagerId())) {
                    userIds.add(row.getManagerId());
                }
            }
        }

        List<MemberWorkloadRespVO> result = new ArrayList<>();
        for (Long userId : userIds) {
            StatsWorkbenchRowVO.WorkloadTaskRow task = taskMap.get(userId);
            StatsWorkbenchRowVO.WorkloadProjectRow project = projectMap.get(userId);
            MemberWorkloadRespVO vo = new MemberWorkloadRespVO();
            vo.setUserId(userId);
            vo.setUserName(task == null ? null : task.getUserName());
            vo.setUnfinishedTasks(task == null ? 0L : nvl(task.getUnfinished()));
            vo.setTotalTasks(task == null ? 0L : nvl(task.getTotal()));
            vo.setManagingProjects(project == null ? 0L : nvl(project.getProjectCount()));
            vo.setProjectNames(splitProjectNames(project == null ? null : project.getProjectNameAgg()));
            result.add(vo);
        }
        sortWorkload(result);
        return result;
    }

    /** 项目名称聚合串拆分，最多保留前 5 个 */
    private static List<String> splitProjectNames(String agg) {
        if (agg == null || agg.isBlank()) {
            return new ArrayList<>();
        }
        return Arrays.stream(agg.split("\\|"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .limit(5)
                .collect(Collectors.toList());
    }

    /**
     * 工作量排序：未完成降序 → 总数降序 → userId 升序。
     * 静态方法便于单测锁死排序口径。
     */
    static void sortWorkload(List<MemberWorkloadRespVO> list) {
        list.sort(Comparator
                .comparingLong(MemberWorkloadRespVO::getUnfinishedTasks).reversed()
                .thenComparing(Comparator.comparingLong(MemberWorkloadRespVO::getTotalTasks).reversed())
                .thenComparing(MemberWorkloadRespVO::getUserId, Comparator.nullsLast(Comparator.naturalOrder())));
    }

    @Override
    public List<MemberTaskRespVO> getMemberTasks(Long userId) {
        if (userId == null) {
            return new ArrayList<>();
        }
        Scope scope = resolveScope();
        // SELF 范围只能查看本人任务：请求他人 id 时安全返回空，不泄露他人负荷
        if (scope.selfOnly() && !userId.equals(scope.ownerId())) {
            return new ArrayList<>();
        }
        List<StatsWorkbenchRowVO.MemberTaskRow> rows = workbenchMapper.selectMemberTasks(
                userId, scope.deptIds);
        List<MemberTaskRespVO> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (StatsWorkbenchRowVO.MemberTaskRow row : rows) {
            MemberTaskRespVO vo = new MemberTaskRespVO();
            vo.setId(row.getId());
            vo.setProjectId(row.getProjectId());
            vo.setProjectName(row.getProjectName());
            vo.setStageName(row.getStageName());
            vo.setStageSort(row.getStageSort());
            vo.setAction(row.getAction());
            vo.setActionSort(row.getActionSort());
            vo.setStatus(row.getStatus());
            vo.setOwnerId(row.getOwnerId());
            vo.setStartTime(row.getStartTime());
            vo.setEndTime(row.getEndTime());
            result.add(vo);
        }
        return result;
    }

    // ==================== 八、告警 ====================

    /**
     * 需要关注的 5 条
     *
     * 按「催人的紧迫度」排序：超时工单（客户在等）→ 库存告急（马上就发不出货）→ 欠款。
     *
     * 三类查询各自 try-catch：任何一块 SQL 出问题（列名改了、表还没建）
     * 都只让该类告警消失并打一条 warn，绝不能把整张工作台打成 500 ——
     * 老板打开首页是来看收入的，不是来看一张报错页的。
     */
    private List<StatsWorkbenchRespVO.Alert> buildAlerts(Scope scope) {
        LocalDateTime now = LocalDateTime.now();
        List<StatsWorkbenchRespVO.Alert> alerts = new ArrayList<>(ALERT_LIMIT);

        appendOverdueTickets(alerts, now, scope);
        if (alerts.size() < ALERT_LIMIT) {
            appendLowStock(alerts, scope);
        }
        if (alerts.size() < ALERT_LIMIT) {
            appendUnpaidProjects(alerts, now, scope);
        }
        return alerts;
    }

    private void appendOverdueTickets(List<StatsWorkbenchRespVO.Alert> alerts, LocalDateTime now,
                                      Scope scope) {
        try {
            LocalDateTime overdueBefore = now.minusHours(SLA_HOURS);
            List<StatsWorkbenchRowVO.OverdueTicket> rows =
                    workbenchMapper.selectOverdueTickets(overdueBefore, ALERT_LIMIT,
                            scope.deptIds, scope.selfOnly, scope.ownerId);
            if (rows == null) {
                return;
            }
            for (StatsWorkbenchRowVO.OverdueTicket row : rows) {
                if (alerts.size() >= ALERT_LIMIT) {
                    return;
                }
                long hours = row.getCreateTime() == null
                        ? SLA_HOURS
                        : ChronoUnit.HOURS.between(row.getCreateTime(), now);
                StatsWorkbenchRespVO.Alert alert = new StatsWorkbenchRespVO.Alert();
                alert.setType(1);
                alert.setTargetId(row.getId());
                alert.setTitle("工单 " + nullToDash(row.getTicketNo()) + " 已超时 " + hours + " 小时");
                alert.setContent(row.getCustomerName() == null ? "客户已删除" : "客户：" + row.getCustomerName());
                alert.setLevel(3);
                alerts.add(alert);
            }
        } catch (Exception ex) {
            log.warn("[getWorkbench] 查询超时工单失败，该类告警跳过：{}", ex.getMessage());
        }
    }

    private void appendLowStock(List<StatsWorkbenchRespVO.Alert> alerts, Scope scope) {
        if (scope.selfOnly()) {
            return;
        }
        try {
            List<StatsWorkbenchRowVO.LowStock> rows = workbenchMapper.selectLowStockProducts(ALERT_LIMIT, scope.deptIds);
            if (rows == null) {
                return;
            }
            for (StatsWorkbenchRowVO.LowStock row : rows) {
                if (alerts.size() >= ALERT_LIMIT) {
                    return;
                }
                StatsWorkbenchRespVO.Alert alert = new StatsWorkbenchRespVO.Alert();
                alert.setType(2);
                alert.setTargetId(row.getProductId());
                alert.setTitle("库存告急：" + nullToDash(row.getProductName()));
                alert.setContent("在库 " + nvl(row.getQuantity()) + "，安全值 " + nvl(row.getAlarmQty()));
                alert.setLevel(2);
                alerts.add(alert);
            }
        } catch (Exception ex) {
            log.warn("[getWorkbench] 查询低库存产品失败，该类告警跳过：{}", ex.getMessage());
        }
    }

    private void appendUnpaidProjects(List<StatsWorkbenchRespVO.Alert> alerts, LocalDateTime now,
                                      Scope scope) {
        try {
            LocalDateTime unpaidBefore = now.minusDays(UNPAID_DAYS);
            List<StatsWorkbenchRowVO.UnpaidProject> rows =
                    workbenchMapper.selectUnpaidProjects(unpaidBefore, ALERT_LIMIT,
                            scope.deptIds, scope.selfOnly, scope.ownerId);
            if (rows == null) {
                return;
            }
            for (StatsWorkbenchRowVO.UnpaidProject row : rows) {
                if (alerts.size() >= ALERT_LIMIT) {
                    return;
                }
                long days = row.getSignTime() == null
                        ? UNPAID_DAYS
                        : ChronoUnit.DAYS.between(row.getSignTime(), now);
                BigDecimal unpaid = money(nvl(row.getSignedAmount()).subtract(nvl(row.getReceivedAmount())));
                StatsWorkbenchRespVO.Alert alert = new StatsWorkbenchRespVO.Alert();
                alert.setType(3);
                alert.setTargetId(row.getProjectId());
                alert.setTitle("签约 " + days + " 天未回齐款：" + nullToDash(row.getProjectName()));
                alert.setContent("待收 ¥" + money(unpaid).toPlainString()
                        + "（签约 ¥" + money(row.getSignedAmount()).toPlainString() + "）");
                alert.setLevel(2);
                alerts.add(alert);
            }
        } catch (Exception ex) {
            log.warn("[getWorkbench] 查询未回款项目失败，该类告警跳过：{}", ex.getMessage());
        }
    }

    // ==================== 公共小工具 ====================

    /**
     * 环比增长率（百分比，1 位小数）
     *
     * 上期为 0 时返回 null：从 0 涨到 100 的增长率在数学上是无穷大，
     * 返回任何数字都是编的。前端把 null 显示成「—」。
     */
    private static BigDecimal growthRate(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous).multiply(HUNDRED).divide(previous, 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return nvl(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static long nvl(Long value) {
        return value == null ? 0L : value;
    }

    private static String nullToDash(String value) {
        return value == null || value.isEmpty() ? "—" : value;
    }

    private static Long nvlLong(Long v) {
        return v == null ? 0L : v;
    }

    @Override
    public WorkbenchCalendarRespVO getCalendar(Integer year, Integer month) {
        LocalDate today = LocalDate.now();
        int y = year == null ? today.getYear() : year;
        int m = month == null ? today.getMonthValue() : month;
        if (m < 1 || m > 12) {
            // 越界直接归到本月：日历是个看板，不该因为参数脏就 500
            y = today.getYear();
            m = today.getMonthValue();
        }
        LocalDate from = LocalDate.of(y, m, 1);
        LocalDate to = from.plusMonths(1);

        WorkbenchCalendarRespVO resp = new WorkbenchCalendarRespVO();
        resp.setYear(y);
        resp.setMonth(m);
        resp.setToday(today.toString());

        Scope scope = resolveScope();
        List<Map<String, Object>> rows = workbenchCalendarMapper.selectMonthEvents(
                from, to, scope.deptIds, scope.selfOnly, scope.ownerId);
        Map<String, WorkbenchCalendarRespVO.DayVO> byDay = new LinkedHashMap<>();
        int total = 0;
        for (Map<String, Object> row : rows) {
            String day = str(row, "day_text");
            if (day == null) {
                continue;
            }
            WorkbenchCalendarRespVO.DayVO dayVO = byDay.computeIfAbsent(day, k -> {
                WorkbenchCalendarRespVO.DayVO d = new WorkbenchCalendarRespVO.DayVO();
                d.setDate(k);
                return d;
            });
            WorkbenchCalendarRespVO.ItemVO item = new WorkbenchCalendarRespVO.ItemVO();
            item.setKind(str(row, "kind"));
            item.setTitle(str(row, "title"));
            item.setStatus(str(row, "status"));
            item.setTime(str(row, "time_text"));
            item.setBizId(str(row, "biz_id"));
            dayVO.getItems().add(item);
            dayVO.setCount(dayVO.getItems().size());
            total++;
        }
        resp.setDays(new ArrayList<>(byDay.values()));
        resp.setTotal(total);
        return resp;
    }

    /**
     * 取列值并转字符串
     *
     * PG 原生查询走 Map 返回时，列名大小写取决于驱动/别名写法，这里两种都试一下 ——
     * 比在 SQL 里到处套引号省事，也不会因为换驱动就取到 null。
     */
    private static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            v = row.get(key.toUpperCase());
        }
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v);
        return s.isBlank() ? null : s;
    }

    @Override
    public List<WorkbenchCategoryDetailRespVO> getCategoryDetail(String name) {
        List<WorkbenchCategoryDetailRespVO> result = new ArrayList<>();
        if (name == null || name.trim().isEmpty()) {
            return result;
        }
        Scope scope = resolveScope();
        if (scope.selfOnly()) {
            return result;
        }
        List<StatsWorkbenchRowVO.CategoryDetail> rows = workbenchMapper.selectCategoryDetail(
                name.trim(), LocalDate.now().minusDays(CATEGORY_DAYS).atStartOfDay(),
                scope.deptIds);
        if (rows == null) {
            return result;
        }
        for (StatsWorkbenchRowVO.CategoryDetail row : rows) {
            WorkbenchCategoryDetailRespVO vo = new WorkbenchCategoryDetailRespVO();
            vo.setPlanId(row.getPlanId());
            vo.setPlanNo(row.getPlanNo());
            vo.setPlanName(row.getPlanName());
            vo.setProductName(row.getProductName());
            vo.setQuantity(row.getQuantity());
            vo.setAmount(money(row.getAmount()));
            vo.setPlanCreateTime(row.getPlanCreateTime());
            result.add(vo);
        }
        return result;
    }
}
