/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util;

import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据范围的请求级缓存
 *
 * <h3>为什么需要</h3>
 * 一次「客户列表」请求里，Service 会先将 deptId 收束一次，Mapper 里再展开一次；
 * 带统计的页面还会顺手查报表。每处都递归查一遍 system_dept 的子部门，
 * 就是同一个问题问数据库 3~5 次。组织树虽然不常变，但递归 CTE 也不便宜。
 *
 * <h3>为什么是 RequestScope 而不是静态 Map</h3>
 * 静态 Map 没有失效点，改了组织树之后要等重启；用 Caffeine 又要引入依赖（硬约束：不新增依赖）。
 * RequestScope 的生命周期天然等于「一次请求」，请求结束自动丢弃，
 * 既不串号也不过期，是这里最合适的粒度。
 *
 * <p>注意：这个 Bean 是通过 scoped proxy 注入到 {@link DeptScopeUtils} 的静态字段上的。
 * 在无请求上下文的地方（定时任务、启动期）调用会抛 IllegalStateException，
 * {@code DeptScopeUtils} 里已经 catch 住并退化为直查，不会让任务失败。
 */
@Component
@RequestScope(proxyMode = ScopedProxyMode.TARGET_CLASS)
public class DeptScopeCache {

    /** deptId → 自身 + 所有下级 id（插入有序，便于日志排查） */
    private final Map<Long, List<Long>> descendantCache = new HashMap<>(8);

    public List<Long> getDescendants(Long deptId) {
        return descendantCache.get(deptId);
    }

    public void putDescendants(Long deptId, List<Long> ids) {
        descendantCache.put(deptId, ids);
    }
}
