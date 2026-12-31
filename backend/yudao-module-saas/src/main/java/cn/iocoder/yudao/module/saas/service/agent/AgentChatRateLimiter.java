/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 站内助手对话的分钟级限流。
 *
 * <p>网关有 apiKey 级限流，但站内 /saas/agent/chat 以前完全没限：一个登录用户
 * 写个循环就能把大模型额度打空，也会把并发连接占满。这里按「租户 + 用户 + 分钟」
 * 在 Redis 计数，多实例共享同一份阈值。
 *
 * <p>与 AgentKeyService 的计数器一样：Redis 故障时降级放行并告警，
 * 不因为限流组件把业务整体拖挂。
 */
@Slf4j
@Component
public class AgentChatRateLimiter {

    private static final String PREFIX = "saas:agent:chat:rl:";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /** 每分钟最多提问次数；0 或负数表示关闭限流 */
    @Value("${saas.agent.chat.rate-limit.per-minute:20}")
    private int perMinute = 20;

    public boolean tryAcquire(Long tenantId, Long userId) {
        if (perMinute <= 0 || userId == null) {
            return true;
        }
        long minute = System.currentTimeMillis() / 60_000L;
        String key = PREFIX + (tenantId == null ? 0L : tenantId) + ":" + userId + ":" + minute;
        try {
            Long count = stringRedisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, Duration.ofMinutes(2));
            }
            return count == null || count <= perMinute;
        } catch (RuntimeException e) {
            log.warn("[tryAcquire][Redis 不可用，对话限流降级放行 key={}]", key, e);
            return true;
        }
    }

    public int getPerMinute() {
        return perMinute;
    }
}
