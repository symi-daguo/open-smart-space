/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 场景自动触发定时任务
 *
 * 周期：fixedDelay = 30 秒（上一轮跑完再等 30 秒，不会因为一轮变慢而堆积）。
 *
 * 三层并发保护，各管一件事：
 *   1. 本类里的 {@link #running}（AtomicBoolean）—— 同一进程内不重叠。
 *      fixedDelay 本身已经能防重叠，但一个方法被手工调用 / 将来被改成 fixedRate 时就靠它兜底。
 *   2. SceneMapper#claimTrigger 的条件 UPDATE —— 跨进程互斥。
 *      多实例部署时两个节点会同时扫到同一个场景，只有影响行数为 1 的那个去下发；
 *      这也是冷却（last_fire_time + cooldownSeconds）的实现方式。
 *   3. 异常逐层 catch —— 单台实例不通、单个场景配置坏，都只影响它自己。
 *
 * 不引入分布式锁（Redis/Redisson）的原因：项目里没有现成的锁工具链，
 * 而「一条带条件的 UPDATE」在这个场景下已经足够严格，还少一个部署依赖。
 *
 * 前提：需要 @EnableScheduling（已加在 YudaoServerApplication 上），
 * 否则本类的 @Scheduled 方法不会被调用，且不会有任何报错。
 */
@Component
@Slf4j
public class SceneTriggerTask {

    /** 同一进程内不重叠执行 */
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Resource
    private SceneTriggerService sceneTriggerService;

    @Scheduled(fixedDelay = 30_000, initialDelay = 20_000)
    public void scanScenes() {
        if (!running.compareAndSet(false, true)) {
            log.warn("[scanScenes] 上一轮还没结束，跳过本轮");
            return;
        }
        long start = System.currentTimeMillis();
        try {
            sceneTriggerService.scanAllTenants();
        } catch (RuntimeException e) {
            // 兜底：scanAllTenants 内部已经按租户/实例/场景三层 catch 过，
            // 能走到这里说明是更外层的问题（比如租户列表读不到），记日志即可
            log.error("[scanScenes] 本轮扫描异常结束", e);
        } finally {
            running.set(false);
            long cost = System.currentTimeMillis() - start;
            if (cost > 10_000L) {
                // 慢于周期的一半就值得关注：通常是某台 HA 响应慢，把整轮拖长了
                log.info("[scanScenes] 本轮耗时 {} ms", cost);
            }
        }
    }

}
