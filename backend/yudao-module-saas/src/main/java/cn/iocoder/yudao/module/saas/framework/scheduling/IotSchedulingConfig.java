/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.scheduling;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * IoT 定时任务的调度线程池
 *
 * 为什么需要它：
 *   Spring Boot 默认给 @Scheduled 的是**单线程**调度器（poolSize = 1）。
 *   本项目有两个周期任务：场景触发 30 秒一轮、告警扫描 60 秒一轮。
 *   单线程下它们会互相顶住 —— 场景任务一旦碰上某台 HA 响应慢（单次最长 10 秒、
 *   多台实例串行就是几十秒），告警扫描就被推迟到同一时刻之后，
 *   表现为「告警延迟了几分钟」，而且日志里看不出任何异常。
 *
 * poolSize = 2：正好一个任务一条线程，不贪多。
 *   线程数开到很大反而会让多台 HA 同时被请求，把门店那台小主机压垮。
 *
 * 注意：定义了自己的 TaskScheduler 之后，Spring Boot 的 TaskSchedulingAutoConfiguration
 * 会自动退让（@ConditionalOnMissingBean），全项目只有这一个调度器；
 * 本项目除这两个任务外没有其它 @Scheduled，不存在互相影响。
 */
@Configuration
public class IotSchedulingConfig {

    @Bean
    public TaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("iot-sched-");
        // 关机时等正在跑的一轮结束（最多 10 秒），避免掐断已经发出去的场景下发
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(10);
        return scheduler;
    }

}
