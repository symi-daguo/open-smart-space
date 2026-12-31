/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.UserGrantDO;
import cn.iocoder.yudao.module.saas.dal.mysql.system.UserGrantMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.MenuMapper;
import cn.iocoder.yudao.module.system.service.permission.UserGrantPermissionSpi;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 个体授权扩展点的实现（saas → system 的回调）
 *
 * 底座 {@code PermissionServiceImpl#hasAnyPermissions} 每次鉴权都会调这里，
 * 所以结果必须走缓存：{@code @Cacheable} 落在本 Bean 上，由 Spring 代理生效
 * （底座注入的是 {@link UserGrantPermissionSpi} 接口，拿到的是代理对象）。
 *
 * 缓存失效的三个来源：
 *   1. 授予 / 撤销 —— {@code UserGrantServiceImpl} 上 {@code @CacheEvict}（事务提交后清）；
 *   2. 到期 —— 靠 {@link UserGrantCacheKeys#USER_GRANT_PERMISSION} 的 5 分钟 TTL 兜底；
 *   3. 菜单被停用 / 删除 —— 同样靠 TTL 兜底（菜单变更很少，不值当为它建反向索引）。
 *
 * 只读，不写库，所以不加事务。
 */
@Service
public class UserGrantPermissionSpiImpl implements UserGrantPermissionSpi {

    @Resource
    private UserGrantMapper userGrantMapper;

    /**
     * 底座 system 模块的 MenuMapper。
     *
     * 字段名带业务前缀（userGrantMenuMapper），不用短名 menuMapper：
     * 本项目曾因跨模块同名 Mapper 字段按名字注入撞车导致启动失败，统一加前缀。
     * 之所以直连 Mapper 而不是走 MenuService：这里只按 id 批量取权限串，
     * 走 Service 会引入「MenuService → PermissionService → 本 Bean」的潜在循环依赖。
     */
    @Resource
    private MenuMapper userGrantMenuMapper;

    @Override
    @Cacheable(cacheNames = UserGrantCacheKeys.USER_GRANT_PERMISSION, key = "#userId")
    public PermissionSnapshot getPermissionSnapshot(Long userId) {
        if (userId == null) {
            return PermissionSnapshot.empty();
        }
        // 1. 取未过期的授权行（过期判断在 SQL 里做）
        List<UserGrantDO> grants = userGrantMapper.selectValidListByUserId(userId);
        if (CollUtil.isEmpty(grants)) {
            return PermissionSnapshot.empty();
        }
        Set<Long> grantedMenuIds = new LinkedHashSet<>();
        Set<Long> deniedMenuIds = new LinkedHashSet<>();
        for (UserGrantDO grant : grants) {
            if (grant.getMenuId() == null) {
                continue;
            }
            if (UserGrantDO.GRANT_TYPE_DENY.equals(grant.getGrantType())) {
                deniedMenuIds.add(grant.getMenuId());
            } else {
                grantedMenuIds.add(grant.getMenuId());
            }
        }
        Set<Long> allMenuIds = new LinkedHashSet<>(grantedMenuIds);
        allMenuIds.addAll(deniedMenuIds);
        if (allMenuIds.isEmpty()) {
            return PermissionSnapshot.empty();
        }

        // 2. 把 menuId 翻成权限串。菜单被删 / 被停用 / 权限串为空 → 视为没有这条授权：
        //    否则「菜单停用了但授权还在」会出现权限串匹配得上、页面上却找不到入口的怪状态。
        List<MenuDO> menus = userGrantMenuMapper.selectList(MenuDO::getId, allMenuIds);
        Set<String> grantedPermissions = new LinkedHashSet<>();
        Set<String> deniedPermissions = new LinkedHashSet<>();
        Set<Long> effectiveGrantedMenuIds = new LinkedHashSet<>();
        Set<Long> effectiveDeniedMenuIds = new LinkedHashSet<>();
        for (MenuDO menu : menus) {
            if (!CommonStatusEnum.ENABLE.getStatus().equals(menu.getStatus())
                    || menu.getPermission() == null || menu.getPermission().isEmpty()) {
                continue;
            }
            if (grantedMenuIds.contains(menu.getId())) {
                effectiveGrantedMenuIds.add(menu.getId());
                grantedPermissions.add(menu.getPermission());
            }
            if (deniedMenuIds.contains(menu.getId())) {
                effectiveDeniedMenuIds.add(menu.getId());
                deniedPermissions.add(menu.getPermission());
            }
        }

        PermissionSnapshot snapshot = new PermissionSnapshot();
        snapshot.setGrantedMenuIds(effectiveGrantedMenuIds);
        snapshot.setDeniedMenuIds(effectiveDeniedMenuIds);
        snapshot.setGrantedPermissions(grantedPermissions);
        snapshot.setDeniedPermissions(deniedPermissions);
        snapshot.setGrantedMenuIdsWithAncestors(expandAncestors(effectiveGrantedMenuIds));
        return snapshot;
    }

    /**
     * 把额外授予的菜单补上祖先（菜单 → 目录）
     *
     * 只影响前端渲染的路由/侧边栏：按钮权限（type=3）单独出现在菜单清单里，
     * 前端拼不出它的父级路由，入口就不会显示 —— 那才是真正的「给了但没生效」。
     * 鉴权不受影响：鉴权用的是权限串集合，与菜单树无关。
     */
    private Set<Long> expandAncestors(Set<Long> menuIds) {
        if (CollUtil.isEmpty(menuIds)) {
            return Collections.emptySet();
        }
        List<MenuDO> allMenus = userGrantMenuMapper.selectList();
        if (CollUtil.isEmpty(allMenus)) {
            return menuIds;
        }
        Map<Long, Long> parentMap = new HashMap<>(allMenus.size());
        for (MenuDO menu : allMenus) {
            parentMap.put(menu.getId(), menu.getParentId());
        }
        Set<Long> result = new LinkedHashSet<>(menuIds);
        for (Long menuId : menuIds) {
            Long parentId = parentMap.get(menuId);
            // 菜单只有三级（目录 → 菜单 → 按钮），循环上限 4 次足够，同时防住脏数据成环
            for (int depth = 0; depth < 4 && parentId != null && parentId > 0; depth++) {
                if (!result.add(parentId)) {
                    break;
                }
                parentId = parentMap.get(parentId);
            }
        }
        return result;
    }

}
