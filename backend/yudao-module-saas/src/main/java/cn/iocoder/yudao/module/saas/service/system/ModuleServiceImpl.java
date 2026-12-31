/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.ModuleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.ModuleUpdateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.ModuleSettingDO;
import cn.iocoder.yudao.module.saas.dal.mysql.system.ModuleSettingMapper;
import cn.iocoder.yudao.module.saas.framework.module.ModuleDefinition;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

/**
 * 板块开关实现。
 *
 * <p>缓存 30 秒而不是永久：多实例部署时，A 实例改了开关，B 实例最多 30 秒后生效，
 * 不需要引入 Redis 广播。单实例本地部署则是立即生效（修改时主动失效本实例缓存）。
 */
@Slf4j
@Service
public class ModuleServiceImpl implements ModuleService {

    private static final long CACHE_TTL_MS = 30_000L;

    @Resource
    private ModuleSettingMapper moduleSettingMapper;

    /** 没有租户上下文时（健康检查、公开分享页）按默认租户读取 */
    @Value("${saas.module.default-tenant-id:1}")
    private Long defaultTenantId;

    private final Map<Long, Snapshot> cache = new ConcurrentHashMap<>();

    private record Snapshot(Map<String, Boolean> enabled, Map<String, Integer> sort, long expireAt) {
    }

    @Override
    public List<ModuleRespVO> getModuleList() {
        Snapshot snapshot = getSnapshot(resolveTenantId());
        List<ModuleRespVO> result = new ArrayList<>();
        for (ModuleDefinition definition : ModuleRegistry.all()) {
            ModuleRespVO vo = new ModuleRespVO();
            vo.setCode(definition.code());
            vo.setName(definition.name());
            vo.setPath(definition.path());
            vo.setCore(definition.core());
            vo.setDefaultEnabled(definition.defaultEnabled());
            vo.setEnabled(snapshot.enabled().getOrDefault(definition.code(), definition.defaultEnabled()));
            vo.setSort(snapshot.sort().getOrDefault(definition.code(), definition.defaultSort()));
            vo.setDescription(definition.description());
            vo.setDependsOn(definition.dependsOn());
            result.add(vo);
        }
        // 被谁依赖：只在「本板块已关闭」时提示，避免页面上出现无意义的常驻红点
        for (ModuleRespVO vo : result) {
            if (Boolean.TRUE.equals(vo.getEnabled())) {
                vo.setBlockedBy(List.of());
                continue;
            }
            List<String> blockedBy = new ArrayList<>();
            for (ModuleDefinition other : ModuleRegistry.all()) {
                if (other.dependsOn().contains(vo.getCode())
                        && Boolean.TRUE.equals(snapshot.enabled().get(other.code()))) {
                    blockedBy.add(other.name());
                }
            }
            vo.setBlockedBy(blockedBy);
        }
        result.sort(Comparator.comparing(ModuleRespVO::getSort)
                .thenComparing(ModuleRespVO::getCode));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateModule(ModuleUpdateReqVO reqVO) {
        ModuleDefinition definition = ModuleRegistry.get(reqVO.getCode());
        if (definition == null) {
            throw exception0(400, "板块不存在：" + reqVO.getCode());
        }
        if (definition.core() && Boolean.FALSE.equals(reqVO.getEnabled())) {
            throw exception0(400, "「" + definition.name() + "」是核心板块，不能关闭");
        }
        Long tenantId = resolveTenantId();
        // 无租户上下文（公开分享页等）时，租户拦截器要求上下文非空；这里临时把上下文绑到解析出的租户上，
        // 查询/写入结束后由 TenantUtils 在 finally 恢复外层上下文，外层已有租户不受影响。
        TenantUtils.execute(tenantId, () -> {
            ModuleSettingDO existing = moduleSettingMapper.selectByTenantIdAndCode(tenantId, reqVO.getCode());
            if (existing == null) {
                ModuleSettingDO row = new ModuleSettingDO();
                row.setTenantId(tenantId);
                row.setModuleCode(reqVO.getCode());
                row.setEnabled(reqVO.getEnabled());
                row.setSort(reqVO.getSort());
                try {
                    moduleSettingMapper.insert(row);
                } catch (DuplicateKeyException e) {
                    // 并发下两个请求同时插入，唯一索引兜底，退化为更新
                    existing = moduleSettingMapper.selectByTenantIdAndCode(tenantId, reqVO.getCode());
                    if (existing == null) {
                        throw e;
                    }
                }
            }
            if (existing != null) {
                existing.setEnabled(reqVO.getEnabled());
                if (reqVO.getSort() != null) {
                    existing.setSort(reqVO.getSort());
                }
                moduleSettingMapper.updateById(existing);
            }
            invalidate(tenantId);
            return null;
        });
        log.info("[module] 租户 {} 板块 {} -> enabled={}, sort={}", tenantId, reqVO.getCode(),
                reqVO.getEnabled(), reqVO.getSort());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetModules() {
        Long tenantId = resolveTenantId();
        TenantUtils.execute(tenantId, () -> {
            moduleSettingMapper.deleteByTenantId(tenantId);
            invalidate(tenantId);
            return null;
        });
        log.info("[module] 租户 {} 板块开关已恢复默认", tenantId);
    }

    @Override
    public boolean isEnabled(String code) {
        ModuleDefinition definition = ModuleRegistry.get(code);
        if (definition == null || definition.core()) {
            return true;
        }
        return getSnapshot(resolveTenantId()).enabled()
                .getOrDefault(code, definition.defaultEnabled());
    }

    @Override
    public boolean isApiEnabled(String path) {
        String code = ModuleRegistry.matchApi(path);
        if (code == null) {
            return true;
        }
        return isEnabled(code);
    }

    @Override
    public Set<String> getDisabledCodes() {
        Snapshot snapshot = getSnapshot(resolveTenantId());
        Set<String> disabled = new LinkedHashSet<>();
        for (ModuleDefinition definition : ModuleRegistry.all()) {
            if (!definition.core()
                    && !snapshot.enabled().getOrDefault(definition.code(), definition.defaultEnabled())) {
                disabled.add(definition.code());
            }
        }
        return disabled;
    }

    @Override
    public Set<String> getEnabledAgentToolPrefixes() {
        Snapshot snapshot = getSnapshot(resolveTenantId());
        Set<String> prefixes = new LinkedHashSet<>();
        for (ModuleDefinition definition : ModuleRegistry.all()) {
            boolean enabled = definition.core()
                    || snapshot.enabled().getOrDefault(definition.code(), definition.defaultEnabled());
            if (enabled) {
                prefixes.addAll(definition.agentToolPrefixes());
            }
        }
        return prefixes;
    }

    private Long resolveTenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        return tenantId != null ? tenantId : defaultTenantId;
    }

    private Snapshot getSnapshot(Long tenantId) {
        Snapshot cached = cache.get(tenantId);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expireAt() > now) {
            return cached;
        }
        synchronized (this) {
            cached = cache.get(tenantId);
            if (cached != null && cached.expireAt() > System.currentTimeMillis()) {
                return cached;
            }
            Snapshot loaded = loadSnapshot(tenantId);
            cache.put(tenantId, loaded);
            return loaded;
        }
    }

    private Snapshot loadSnapshot(Long tenantId) {
        Map<String, Boolean> enabled = new HashMap<>();
        Map<String, Integer> sort = new HashMap<>();
        for (ModuleDefinition definition : ModuleRegistry.all()) {
            enabled.put(definition.code(), definition.core() || definition.defaultEnabled());
            sort.put(definition.code(), definition.defaultSort());
        }
        // 公开分享页（/admin-api/saas/plan/share/public/**）不带 tenant-id 头，进来时上下文为空；
        // 缓存 30s 过期后的首个公开请求直接打 mapper，租户拦截器会因上下文为空抛 NPE（500）。
        // 这里用 TenantUtils 把上下文临时绑到解析出的租户上执行查询，结束后恢复外层上下文。
        List<ModuleSettingDO> rows = TenantUtils.execute(tenantId,
                () -> moduleSettingMapper.selectListByTenantId(tenantId));
        for (ModuleSettingDO row : rows) {
            ModuleDefinition definition = ModuleRegistry.get(row.getModuleCode());
            if (definition == null) {
                continue;
            }
            if (!definition.core() && row.getEnabled() != null) {
                enabled.put(definition.code(), row.getEnabled());
            }
            if (row.getSort() != null) {
                sort.put(definition.code(), row.getSort());
            }
        }
        return new Snapshot(Map.copyOf(enabled), Map.copyOf(sort), System.currentTimeMillis() + CACHE_TTL_MS);
    }

    private void invalidate(Long tenantId) {
        cache.remove(tenantId);
    }
}