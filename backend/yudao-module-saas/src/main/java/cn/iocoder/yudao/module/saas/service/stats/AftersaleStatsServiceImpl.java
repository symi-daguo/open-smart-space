/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.AftersaleStatsMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.stats.StatsErrorCode.STATS_DATE_RANGE_INVALID;

/**
 * 售后统计 Service 实现
 *
 * <h3>SLA 口径（页面上必须同步写出来）</h3>
 * crm_aftersale 表**没有** expect_finish_time / sla_hours 这类列（见 crm-aftersale-schema.sql），
 * 所以超时判定用固定口径：**建单时间超过 72 小时、且仍未完成**（状态 1 待派单 / 2 待接收 /
 * 3 服务中）。已取消(0)、已完成(4)、已关单(5) 都不算超时。
 * 这里刻意不在 SQL 里写死 72，而是由 {@link #SLA_HOURS} 常量 + Kpi.slaHours 一起返回，
 * 前端把「72 小时」显示在页面上 —— 口径写在代码里、页面不写，用户只能猜。
 *
 * <h3>三条贯穿全文件的约定</h3>
 *  1. 聚合全部下推给数据库（AftersaleStatsMapper），Java 只做「补 0 / 翻译名字」；
 *  2. 日期区间左闭右开，与 StatsServiceImpl 同一口径（那边是私有方法，不能复用，
 *     所以这里重写一份小实现，行为对齐 resolveRange）；
 *  3. deptId / typeId 用 0 当「不限」哨兵（dept_id 从 100 起、type_id 是雪花 id，
 *     都不会是 0），status 用 -1 当哨兵（0 是合法状态「已取消」）。
 */
@Service
@Validated
@Slf4j
public class AftersaleStatsServiceImpl implements AftersaleStatsService {

    /** 超时口径：建单超过 72 小时仍未完成 */
    private static final int SLA_HOURS = 72;
    /** 趋势图固定看 30 天 */
    private static final int TREND_DAYS = 30;
    /** 「不限状态」哨兵：0 是合法的「已取消」，不能拿 0 当通配 */
    private static final int STATUS_ALL = -1;

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final Map<Integer, String> SOURCE_LABELS = Map.of(
            1, "客户报修", 2, "内部创建", 3, "项目转售后");

    @Resource
    private AftersaleStatsMapper aftersaleStatsMapper;
    @Resource
    private AdminUserApi adminUserApi;

    // ==================== 一、KPI ====================

    @Override
    public StatsAftersaleRespVO.Kpi getKpi(StatsAftersaleReqVO reqVO) {
        Range range = resolveRange(reqVO);
        StatsAftersaleRespVO.Kpi kpi = aftersaleStatsMapper.selectKpi(
                range.start, range.end, range.deptId, range.typeId);
        if (kpi == null) {
            kpi = new StatsAftersaleRespVO.Kpi();
        }
        // 超时数是「当前时点」的：不受日期区间限制，也不看「状态」筛选 ——
        // 它是一份待办（现在该处理哪几张单），被状态筛选藏起来就失去意义了。
        // 类型 / 门店仍然生效，否则「看某个门店的超时情况」这个最常见用法就废了。
        Long overdue = aftersaleStatsMapper.selectOverdueCount(
                overdueBefore(), range.deptId, range.typeId, STATUS_ALL);
        kpi.setOverdue(overdue == null ? 0L : overdue);
        kpi.setSlaHours(SLA_HOURS);
        return kpi;
    }

    // ==================== 二、趋势 ====================

    /**
     * 近 30 天每日新建 + 完工
     *
     * 锚点是「筛选的结束日期」而不是今天：用户在翻 9 月的报表时，
     * 看到的是 9 月那 30 天，而不是「今天往前 30 天里 9 月的那几天」。
     * 缺天必须补 0 —— 只画有数据的点会让折线在没工单的日子直接连过去，
     * 看起来像那几天也有人报修。
     */
    @Override
    public StatsAftersaleRespVO.Trend getTrend(StatsAftersaleReqVO reqVO) {
        Range range = resolveRange(reqVO);
        LocalDate endDate = range.endDate;
        LocalDate startDate = endDate.minusDays(TREND_DAYS - 1L);
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.plusDays(1).atStartOfDay();

        Map<String, Long> created = toCountMap(aftersaleStatsMapper.selectCreatedTrend(
                start, end, range.deptId, range.typeId, range.status));
        Map<String, Long> finished = toCountMap(aftersaleStatsMapper.selectFinishedTrend(
                start, end, range.deptId, range.typeId, range.status));

        List<StatsAftersaleRespVO.TrendPoint> points = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            String day = startDate.plusDays(i).format(DAY_FMT);
            StatsAftersaleRespVO.TrendPoint point = new StatsAftersaleRespVO.TrendPoint();
            point.setDate(day);
            point.setCreated(created.getOrDefault(day, 0L));
            point.setFinished(finished.getOrDefault(day, 0L));
            points.add(point);
        }
        StatsAftersaleRespVO.Trend trend = new StatsAftersaleRespVO.Trend();
        trend.setDays(TREND_DAYS);
        trend.setPoints(points);
        return trend;
    }

    // ==================== 三、类型 / 来源分布 ====================

    @Override
    public List<StatsCommonVO.CodeCount> getTypeDistribution(StatsAftersaleReqVO reqVO) {
        Range range = resolveRange(reqVO);
        List<StatsCommonVO.CodeCount> rows = aftersaleStatsMapper.selectGroupByType(
                range.start, range.end, range.deptId, range.typeId, range.status);
        for (StatsCommonVO.CodeCount row : rows) {
            if (row.getLabel() == null || row.getLabel().isBlank()) {
                row.setLabel("未选类型");
            }
        }
        return rows;
    }

    @Override
    public List<StatsCommonVO.CodeCount> getSourceDistribution(StatsAftersaleReqVO reqVO) {
        Range range = resolveRange(reqVO);
        List<StatsCommonVO.CodeCount> rows = aftersaleStatsMapper.selectGroupBySource(
                range.start, range.end, range.deptId, range.typeId, range.status);
        for (StatsCommonVO.CodeCount row : rows) {
            String code = row.getCode();
            row.setLabel(code == null ? "未填来源" : SOURCE_LABELS.getOrDefault(parseInt(code), "未知(" + code + ")"));
        }
        return rows;
    }

    // ==================== 四、师傅排行 ====================

    @Override
    public List<StatsAftersaleRespVO.Worker> getWorkerRank(StatsAftersaleReqVO reqVO) {
        Range range = resolveRange(reqVO);
        List<StatsAftersaleRespVO.Worker> rows = aftersaleStatsMapper.selectWorkerRank(
                range.start, range.end, range.deptId, range.typeId, range.status);
        fillWorkerNames(rows);
        return rows;
    }

    // ==================== 五、超时清单 ====================

    @Override
    public List<StatsAftersaleRespVO.OverdueTicket> getOverdueList(StatsAftersaleReqVO reqVO) {
        Range range = resolveRange(reqVO);
        LocalDateTime now = LocalDateTime.now();
        // 与 KPI 的超时卡用同一组条件（不受日期区间、也不受状态筛选），
        // 否则会出现「卡片显示 8 单、清单只有 5 条」这种对不上的情况
        List<StatsAftersaleRespVO.OverdueTicket> rows = aftersaleStatsMapper.selectOverdueList(
                overdueBefore(), range.deptId, range.typeId, STATUS_ALL);

        Set<Long> userIds = rows.stream().map(StatsAftersaleRespVO.OverdueTicket::getAssignUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> userMap = getUserMap(userIds);
        for (StatsAftersaleRespVO.OverdueTicket row : rows) {
            // 已经超时多少小时：页面上直接显示「已超 128 小时」比显示建单时间更有紧迫感
            if (row.getCreateTime() != null) {
                row.setOverdueHours(Math.max(Duration.between(row.getCreateTime(), now).toHours(), 0L));
            }
            AdminUserRespDTO user = row.getAssignUserId() == null ? null : userMap.get(row.getAssignUserId());
            if (user != null) {
                row.setAssignUserName(user.getNickname());
            }
        }
        return rows;
    }

    // ==================== 公共小工具 ====================

    /**
     * 查询条件归一化
     *
     * 不传日期就用本月（与 stats 其它页一致）；startDate &gt; endDate 直接报错，
     * 静默返回一堆 0 会让老板以为这个月没工单。
     */
    private Range resolveRange(StatsAftersaleReqVO reqVO) {
        LocalDate today = LocalDate.now();
        StatsAftersaleReqVO query = reqVO == null ? new StatsAftersaleReqVO() : reqVO;
        LocalDate startDate = query.getStartDate() == null ? today.withDayOfMonth(1) : query.getStartDate();
        LocalDate endDate = query.getEndDate() == null ? today : query.getEndDate();
        if (startDate.isAfter(endDate)) {
            throw exception(STATS_DATE_RANGE_INVALID);
        }
        Range range = new Range();
        range.startDate = startDate;
        range.endDate = endDate;
        range.start = startDate.atStartOfDay();
        // 左闭右开：结束日 23:59:59 建的单必须算进来
        range.end = endDate.plusDays(1).atStartOfDay();
        range.deptId = query.getDeptId() == null ? 0L : query.getDeptId();
        range.typeId = query.getTypeId() == null ? 0L : query.getTypeId();
        range.status = normalizeStatus(query.getStatus());
        return range;
    }

    /**
     * 状态归一
     *
     * 只有 0~5 是合法状态，其余（含 null）一律当「不限」。
     * 传 0 是合法筛选（只看已取消单），不能顺手当成「不限」。
     */
    private static int normalizeStatus(Integer status) {
        if (status == null || status < 0 || status > 5) {
            return STATUS_ALL;
        }
        return status;
    }

    private static LocalDateTime overdueBefore() {
        return LocalDateTime.now().minusHours(SLA_HOURS);
    }

    private static Map<String, Long> toCountMap(List<StatsCommonVO.CodeCount> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Long> map = new HashMap<>();
        for (StatsCommonVO.CodeCount row : rows) {
            if (row.getCode() != null) {
                map.put(row.getCode(), row.getCnt() == null ? 0L : row.getCnt());
            }
        }
        return map;
    }

    private void fillWorkerNames(List<StatsAftersaleRespVO.Worker> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> userIds = rows.stream().map(StatsAftersaleRespVO.Worker::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> userMap = getUserMap(userIds);
        for (StatsAftersaleRespVO.Worker row : rows) {
            AdminUserRespDTO user = row.getUserId() == null ? null : userMap.get(row.getUserId());
            // 用户被删/停用后昵称查不到：显示「用户 {id}」而不是空白，
            // 否则排行榜上会出现一行没有名字的「18 单」
            row.setUserName(user != null ? user.getNickname()
                    : (row.getUserId() == null ? "未指派" : "用户 " + row.getUserId()));
        }
    }

    private Map<Long, AdminUserRespDTO> getUserMap(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return adminUserApi.getUserMap(userIds);
    }

    private static Integer parseInt(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** 一次请求的日期 / 筛选上下文 */
    private static final class Range {
        private LocalDate startDate;
        private LocalDate endDate;
        /** 查询下界 = startDate 00:00:00 */
        private LocalDateTime start;
        /** 查询上界 = endDate + 1 天 00:00:00 */
        private LocalDateTime end;
        /** 门店，0 表示全部（走客户的门店，工单表没有 dept_id） */
        private long deptId;
        /** 售后类型，0 表示全部 */
        private long typeId;
        /** 状态，-1 表示全部 */
        private int status;
    }

}
