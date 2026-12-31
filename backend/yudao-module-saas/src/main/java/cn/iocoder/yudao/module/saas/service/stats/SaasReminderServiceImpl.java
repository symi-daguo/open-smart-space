/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.SaasReminderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchCalendarMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stats.WorkbenchMapper;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRowVO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.service.notify.NotifySendService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务待办提醒实现
 *
 * 数据口径全部复用工作台已有的查询，不另写一套：
 *   今天的日程事件 → WorkbenchCalendarMapper（与日历卡片同源，两边不会对不上）
 *   逾期工单 / 低库存 → WorkbenchMapper（与「风险预警」卡片同源）
 */
@Slf4j
@Service
public class SaasReminderServiceImpl implements SaasReminderService {

    /** 与 SQL 里的模板 code 一致；改这里必须同步改模板表 */
    private static final String TEMPLATE_CODE = "saas-reminder-daily";

    /** 工单超过多少小时算逾期：与工作台预警同一口径 */
    private static final int SLA_HOURS = 24;

    @Resource
    private NotifySendService notifySendService;
    @Resource
    private SaasReminderMapper saasReminderMapper;
    @Resource
    private WorkbenchCalendarMapper workbenchCalendarMapper;
    @Resource
    private WorkbenchMapper workbenchMapper;
    @Resource
    private CustomerMapper customerMapper;

    @Override
    public Map<String, Object> scanAndSend(Long userId, boolean force) {
        Map<String, Object> result = new LinkedHashMap<>();
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();

        if (!force && saasReminderMapper.countSentSince(userId, TEMPLATE_CODE, dayStart) > 0) {
            result.put("sent", false);
            result.put("reason", "今天已经发过提醒（需要重复发请带 force=true）");
            return result;
        }

        String summary = buildSummary(today);
        if (summary == null) {
            // 今天没事可提醒：不发空消息。发一条「今天没有待办」等于制造噪音
            result.put("sent", false);
            result.put("reason", "今天没有需要提醒的事项");
            return result;
        }

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("summary", summary);
        Long messageId = notifySendService.sendSingleNotifyToAdmin(userId, TEMPLATE_CODE, params);

        result.put("sent", true);
        result.put("messageId", String.valueOf(messageId));
        result.put("summary", summary);
        log.info("[scanAndSend][用户 {} 的今日提醒已发送，消息 {}：{}]", userId, messageId, summary);
        return result;
    }

    /**
     * 拼汇总文案
     *
     * 只数「今天该做」和「已经拖过期」的，不把整月数据算进来 —— 提醒的不是月报。
     */
    private String buildSummary(LocalDate today) {
        StringBuilder sb = new StringBuilder();
        // 部门数据范围与工作台同源：null = 超管不限；SELF 按归属人收窄
        DeptScopeUtils.RawScope raw = DeptScopeUtils.resolveRawScope();
        List<Long> deptIds = raw.deptIds();
        boolean selfOnly = raw.selfOnly();
        Long ownerId = raw.ownerId();

        // 1. 今天的日程事件（按类型计数，不逐条列，一条消息装不下几十条）
        List<Map<String, Object>> events =
                workbenchCalendarMapper.selectMonthEvents(today, today.plusDays(1), deptIds, selfOnly, ownerId);
        int total = events == null ? 0 : events.size();
        if (total > 0) {
            Map<String, Integer> byKind = new LinkedHashMap<>();
            for (Map<String, Object> row : events) {
                String kind = str(row, "kind");
                byKind.merge(kind == null ? "other" : kind, 1, Integer::sum);
            }
            sb.append("今日安排 ").append(total).append(" 项");
            if (!byKind.isEmpty()) {
                sb.append("（");
                boolean first = true;
                for (Map.Entry<String, Integer> e : byKind.entrySet()) {
                    if (!first) {
                        sb.append("、");
                    }
                    sb.append(kindLabel(e.getKey())).append(" ").append(e.getValue());
                    first = false;
                }
                sb.append("）");
            }
        }

        // 2. 逾期工单
        try {
            List<StatsWorkbenchRowVO.OverdueTicket> tickets =
                    workbenchMapper.selectOverdueTickets(LocalDateTime.now().minusHours(SLA_HOURS), 100,
                            deptIds, selfOnly, ownerId);
            int n = tickets == null ? 0 : tickets.size();
            if (n > 0) {
                append(sb, "超 " + SLA_HOURS + " 小时未处理工单 " + n + " 个");
            }
        } catch (Exception e) {
            log.warn("[buildSummary] 逾期工单统计失败，跳过: {}", e.getMessage());
        }

        // 3. 低库存（库存余额无归属人列，SELF 安全默认不统计）
        try {
            List<StatsWorkbenchRowVO.LowStock> stocks = selfOnly
                    ? null
                    : workbenchMapper.selectLowStockProducts(100, deptIds);
            int n = stocks == null ? 0 : stocks.size();
            if (n > 0) {
                append(sb, "低于安全库存物料 " + n + " 项");
            }
        } catch (Exception e) {
            log.warn("[buildSummary] 低库存统计失败，跳过: {}", e.getMessage());
        }

        // 4. 超期未跟进客户（next_follow_time < now 且未流失；数据范围在 Mapper 内按当前账号收束）
        try {
            Long overdue = customerMapper.selectCountOverdueFollow(LocalDateTime.now());
            if (overdue != null && overdue > 0) {
                append(sb, "超期未跟进客户 " + overdue + " 个");
            }
        } catch (Exception e) {
            log.warn("[buildSummary] 超期未跟进客户统计失败，跳过: {}", e.getMessage());
        }

        return sb.isEmpty() ? null : sb.toString();
    }

    private static void append(StringBuilder sb, String part) {
        if (!sb.isEmpty()) {
            sb.append("；");
        }
        sb.append(part);
    }

    private static String kindLabel(String kind) {
        return switch (kind) {
            case "project_start" -> "开工";
            case "project_end" -> "完工";
            case "task_start" -> "任务";
            case "task_end" -> "任务截止";
            case "dispatch_start" -> "派工";
            case "appointment" -> "预约";
            case "follow" -> "跟进";
            default -> "其他";
        };
    }

    private static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            v = row.get(key.toUpperCase());
        }
        return v == null ? null : String.valueOf(v);
    }
}
