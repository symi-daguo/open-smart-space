/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 设备告警扫描定时任务
 *
 * 周期：fixedDelay = 60 秒（上一轮结束再等 60 秒）。
 *
 * 为什么每个租户单独跑：
 *   iot_alert_rule / iot_alert_event 都有 tenant_id，租户拦截器靠 TenantContextHolder 拼条件。
 *   定时任务线程里没有租户上下文，不显式设置的话 SQL 会拼不出 tenant_id：
 *   轻则一条都查不到（静默不告警），重则拼出错误的恒真条件。所以逐租户 TenantUtils.execute。
 *
 * 并发保护（多实例部署）：
 *   1. 本类的 AtomicBoolean：同一进程内不重叠；
 *   2. 跨进程**没有分布式锁**，两个节点会各扫一遍。重复的后果被去重窗口吸收：
 *      同一 (规则, 对象) 10 分钟内只落一条事件，而两个节点的判断结果通常一致，
 *      所以正常情况下第二份会被去重挡掉；
 *      极端同时刻（毫秒级撞上）理论上可能各插一条，代价是重复一条日志，不影响指令下发。
 *      ——场景自动触发那侧的重复代价是「灯被开两次」，所以那边必须用数据库条件更新抢锁；
 *      告警这侧的重复代价只是一条重复日志，不值得为它引入分布式锁。
 *   3. 异常逐层 catch：单规则失败不影响其它规则（AlertServiceImpl 内部已经 catch），
 *      单租户失败不影响其它租户。
 */
@Component
@Slf4j
public class AlertScanTask {

    private final AtomicBoolean running = new AtomicBoolean(false);

    @Resource
    private AlertService alertService;
    @Resource
    private TenantFrameworkService tenantFrameworkService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void scanAlerts() {
        if (!running.compareAndSet(false, true)) {
            log.warn("[scanAlerts] 上一轮还没结束，跳过本轮");
            return;
        }
        long start = System.currentTimeMillis();
        try {
            List<Long> tenantIds = tenantFrameworkService.getTenantIds();
            if (tenantIds == null || tenantIds.isEmpty()) {
                return;
            }
            for (Long tenantId : tenantIds) {
                try {
                    TenantUtils.execute(tenantId, alertService::evaluate);
                } catch (RuntimeException e) {
                    log.error("[scanAlerts][租户({}) 告警扫描失败，继续下一个租户]", tenantId, e);
                }
            }
        } catch (RuntimeException e) {
            log.error("[scanAlerts] 本轮扫描异常结束", e);
        } finally {
            running.set(false);
            long cost = System.currentTimeMillis() - start;
            if (cost > 30_000L) {
                // 超过周期一半就值得记一笔：通常是某台 HA 探活慢（每台最长 5 秒）
                log.info("[scanAlerts] 本轮耗时 {} ms", cost);
            }
        }
    }

}
