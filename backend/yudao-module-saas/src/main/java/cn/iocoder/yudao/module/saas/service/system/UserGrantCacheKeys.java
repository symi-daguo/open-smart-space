/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

/**
 * 员工个体授权的缓存名
 *
 * <h3>为什么单独一个常量类</h3>
 * 写入侧（{@code UserGrantServiceImpl}，清缓存）和读取侧（{@code UserGrantPermissionSpiImpl}，写缓存）
 * 不在同一个类里，两边必须用**完全相同的字符串**才会命中同一个 Redis key。
 * 底座是用 {@code RedisKeyConstants} 管这类常量的，但那个类在 yudao-module-system，
 * 属于上游代码，不想为了一个自研缓存往里加常量，放自己模块里更干净。
 *
 * <h3>为什么是 5 分钟，而不是永久</h3>
 * 缓存里放的是「额外授予 / 显式拒绝的菜单集合」。授权变更会主动清缓存，
 * 但**到期**（expire_time 到点）不会触发任何写操作，没人会来清。
 * 没有 TTL 的话，一条「到 10:00 为止」的临时授权会一直有效到下次改动或重启 ——
 * 那是最坏的一种失败方式（权限收不回来）。5 分钟是最长可接受的超期窗口。
 */
public final class UserGrantCacheKeys {

    /**
     * 员工个体授权快照，key = userId
     *
     * 井号后面的 {@code 5m} 是 yudao {@code TimeoutRedisCacheManager} 的自定义 TTL 语法
     * （见 yudao-spring-boot-starter-redis 的 TimeoutRedisCacheManager），落库时会被剥掉。
     */
    public static final String USER_GRANT_PERMISSION = "user_grant_permission#5m";

    private UserGrantCacheKeys() {
    }

}
