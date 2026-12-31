/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.scoring;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 打分窗口到点自动收尾。
 *
 * <p>对应业务流程图（单场闭环）里的两个「自动」节点：
 * 「自动关闭打分入口 / 永久锁定本场禁止补打」→「自动现场抽奖」。
 *
 * <p>之前这两步都要主持人手点，图上写的是自动，这里补上。
 * 有票才自动抽，没票只关窗不开奖（没人可抽，硬抽会报错）。
 */
@Component
@Slf4j
public class ScoringAutoCloseTask {

    @Resource
    private ScoringService scoringService;

    /** 15 秒扫一次：比 2 分钟窗口细，误差可接受，也不会给库太大压力 */
    @Scheduled(fixedDelay = 15_000, initialDelay = 20_000)
    public void autoCloseExpired() {
        try {
            scoringService.autoCloseExpired();
        } catch (Exception e) {
            // 定时任务不能抛出去，否则这轮之后就不再调度
            log.error("[autoCloseExpired][扫描失败]", e);
        }
    }
}
