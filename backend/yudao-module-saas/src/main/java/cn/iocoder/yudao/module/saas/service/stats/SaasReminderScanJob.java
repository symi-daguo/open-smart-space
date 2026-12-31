/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 每日业务待办提醒
 *
 * 每天 8:00 给超管发一条汇总站内信（今天安排 + 逾期工单 + 低库存）。
 *
 * 为什么不接 yudao 的 JobHandler：
 *   那种要往 infra_job 表插记录、配 cron、开执行器，为一个纯读的提醒做这些过重。
 *   Spring 自带的 @Scheduled 在本项目已启用（quartz starter 上有 @EnableScheduling）。
 *
 * 只发超管（id=1）：目前没有「谁负责哪块」的稳定映射，按部门分发容易发错人；
 * 先做到「有人能看到」，分发规则等有了明确归属再谈。
 *
 * <p><b>为什么必须逐租户 TenantUtils.execute（此前修正）</b>
 * 之前这里直接调 service，日志里每天 8:00 一条
 * {@code NullPointerException: TenantContextHolder 不存在租户编号！}，
 * 从上线起**每日提醒从未成功发出过**——@Scheduled 线程没有 HTTP 上下文，
 * 租户拦截器拿不到租户编号就直接抛。这不是「偶发失败」，是 100% 失败且没人发现。
 * 做法照 {@code AlertScanTask}：定时任务里凡是要碰带 tenant_id 的表，
 * 一律走 TenantFrameworkService 取租户列表 + TenantUtils.execute 逐个进上下文。
 *
 * <p><b>多租户的已知局限（如实记下，不要当成已解决）</b>
 * 这里对每个租户都发给固定 id=1。单租户部署下这就是对的；
 * 如果将来真有第二个租户，它没有 id=1 的超级管理员，该租户会失败并记 error 日志
 * （逐租户 catch，不影响其它租户，也不会误发到别的租户）。
 * 到那时应改成「发给各自租户的超管」，而不是继续用这个固定 id。
 */
@Slf4j
@Component
public class SaasReminderScanJob {

    private static final long ADMIN_USER_ID = 1L;

    @Resource
    private SaasReminderService saasReminderService;
    @Resource
    private TenantFrameworkService tenantFrameworkService;

    @Scheduled(cron = "0 0 8 * * ?")
    public void scanDaily() {
        List<Long> tenantIds;
        try {
            tenantIds = tenantFrameworkService.getTenantIds();
        } catch (RuntimeException e) {
            log.error("[scanDaily] 取租户列表失败，今日提醒整体跳过", e);
            return;
        }
        if (tenantIds == null || tenantIds.isEmpty()) {
            log.warn("[scanDaily] 没有任何启用租户，今日提醒跳过");
            return;
        }
        for (Long tenantId : tenantIds) {
            try {
                TenantUtils.execute(tenantId, () -> saasReminderService.scanAndSend(ADMIN_USER_ID, false));
            } catch (RuntimeException e) {
                // 定时任务不能因为一次失败就中断调度链；单租户失败不影响其它租户
                log.error("[scanDaily][租户({}) 今日提醒发送失败，继续下一个租户]", tenantId, e);
            }
        }
    }
}
