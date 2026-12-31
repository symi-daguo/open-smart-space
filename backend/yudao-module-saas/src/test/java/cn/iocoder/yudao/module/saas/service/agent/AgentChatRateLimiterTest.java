/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 站内对话分钟级限流：阈值内放行、超过拒绝、Redis 故障降级放行。
 */
public class AgentChatRateLimiterTest {

    private AgentChatRateLimiter limiter(StringRedisTemplate redis, int perMinute) throws Exception {
        AgentChatRateLimiter limiter = new AgentChatRateLimiter();
        Field f = AgentChatRateLimiter.class.getDeclaredField("stringRedisTemplate");
        f.setAccessible(true);
        f.set(limiter, redis);
        Field p = AgentChatRateLimiter.class.getDeclaredField("perMinute");
        p.setAccessible(true);
        p.set(limiter, perMinute);
        return limiter;
    }

    @Test
    @SuppressWarnings("unchecked")
    void 每分钟阈值内放行_超过拒绝() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenReturn(1L, 2L, 3L);

        AgentChatRateLimiter limiter = limiter(redis, 2);

        assertTrue(limiter.tryAcquire(1L, 99L));
        assertTrue(limiter.tryAcquire(1L, 99L));
        assertFalse(limiter.tryAcquire(1L, 99L));

        // 只在第一次计数时设置过期，避免每次请求都把窗口往后推
        verify(redis, times(1)).expire(anyString(), any(java.time.Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void Redis故障时降级放行() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenThrow(new RuntimeException("redis down"));

        assertTrue(limiter(redis, 1).tryAcquire(1L, 99L));
    }

    @Test
    void 未登录用户不计数() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        assertTrue(limiter(redis, 1).tryAcquire(1L, null));
        verifyNoInteractions(redis);
    }
}
