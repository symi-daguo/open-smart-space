/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.EffectivePermissionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.GrantCandidateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserOptionRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.UserGrantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleMenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.MenuMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMenuMapper;
import cn.iocoder.yudao.module.system.enums.permission.MenuTypeEnum;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.permission.UserGrantPermissionSpi;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_USER_ID_INVALID;

/**
 * 员工个体授权 Service 实现（读侧）
 *
 * <h3>这里的「角色带来什么」怎么算</h3>
 * 直接复用底座的数据模型，不自己发明口径：
 * {@code system_user_role} → {@code system_role_menu} → {@code system_menu}。
 * 只要角色启用、菜单启用，就算角色带来了。
 * 超管单独处理：底座里超管走 {@code *:*:*}，不需要 system_role_menu 行，
 * 所以 super_admin 的「角色权限」= 全部按钮权限。
 *
 * <h3>为什么不缓存候选树</h3>
 * 它只在管理员打开授权页时算一次，不参与鉴权热路径；
 * 缓存反而会引入「菜单刚加完树里没有」的迷惑现象。
 */
@Service
@Validated
public class UserGrantQueryServiceImpl implements UserGrantQueryService {

    @Resource
    private PermissionService userGrantPermissionService;

    /** 底座 system 模块的 RoleService，字段名带业务前缀避免跨模块同名注入撞车 */
    @Resource
    private RoleService userGrantRoleService;

    @Resource
    private RoleMenuMapper userGrantRoleMenuMapper;

    @Resource
    private MenuMapper userGrantMenuMapper;

    /** 个体授权快照（额外授予 / 显式拒绝），与鉴权链路读的是同一份缓存 */
    @Resource
    private UserGrantPermissionSpi userGrantPermissionSpi;

    @Resource
    private AdminUserService userGrantUserService;

    // ==================== 员工下拉 ====================

    @Override
    public List<UserOptionRespVO> getUserOptions(String keyword) {
        List<AdminUserDO> users = userGrantUserService.getUserListAll();
        if (CollUtil.isEmpty(users)) {
            return Collections.emptyList();
        }
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        List<UserOptionRespVO> result = new ArrayList<>();
        for (AdminUserDO user : users) {
            if (!kw.isEmpty() && !match(user, kw)) {
                continue;
            }
            UserOptionRespVO vo = new UserOptionRespVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
            vo.setMobile(user.getMobile());
            vo.setStatus(user.getStatus());
            result.add(vo);
            // 上限 100：左边栏是给人找人的，不是给机器遍历的，
            // 关键字越打越精确，不需要一次把全租户都塞给前端
            if (result.size() >= 100) {
                break;
            }
        }
        return result;
    }

    private boolean match(AdminUserDO user, String kw) {
        return contains(user.getUsername(), kw) || contains(user.getNickname(), kw) || contains(user.getMobile(), kw);
    }

    private boolean contains(String value, String kw) {
        return value != null && value.toLowerCase().contains(kw);
    }

    // ==================== 候选权限树 ====================

    @Override
    public List<GrantCandidateRespVO> getCandidates(Long userId) {
        validateUserId(userId);
        RoleContext roleContext = loadRoleContext(userId);
        UserGrantPermissionSpi.PermissionSnapshot snapshot = userGrantPermissionSpi.getPermissionSnapshot(userId);

        // 已配置的个体授权（只算当前有效的，过期的不算「已配置」）
        Map<Long, Integer> configured = new LinkedHashMap<>();
        snapshot.getGrantedMenuIds().forEach(menuId -> configured.put(menuId, UserGrantDO.GRANT_TYPE_EXTRA));
        snapshot.getDeniedMenuIds().forEach(menuId -> configured.put(menuId, UserGrantDO.GRANT_TYPE_DENY));

        // 只保留按钮及其祖先链（目录/菜单），没有按钮的分支不进树
        Map<Long, MenuDO> menuMap = loadEnableMenuMap();
        Map<Long, MenuDO> relevant = new LinkedHashMap<>();
        for (MenuDO menu : menuMap.values()) {
            if (!isButton(menu)) {
                continue;
            }
            addWithAncestors(menu, menuMap, relevant);
        }
        if (relevant.isEmpty()) {
            return Collections.emptyList();
        }

        // 两趟：先建节点，再挂 children（顺序按 sort、id，与菜单管理页一致）
        Map<Long, GrantCandidateRespVO> nodeMap = new LinkedHashMap<>();
        Map<Long, Long> parentIdMap = new LinkedHashMap<>();
        relevant.values().stream()
                .sorted((a, b) -> {
                    int sortA = a.getSort() == null ? 0 : a.getSort();
                    int sortB = b.getSort() == null ? 0 : b.getSort();
                    return sortA != sortB ? Integer.compare(sortA, sortB) : Long.compare(a.getId(), b.getId());
                })
                .forEach(menu -> {
                    nodeMap.put(menu.getId(), toNode(menu, roleContext, configured));
                    parentIdMap.put(menu.getId(), menu.getParentId());
                });

        List<GrantCandidateRespVO> roots = new ArrayList<>();
        for (GrantCandidateRespVO node : nodeMap.values()) {
            GrantCandidateRespVO parent = nodeMap.get(parentIdMap.get(node.getId()));
            if (parent == null) {
                roots.add(node);
                continue;
            }
            if (parent.getChildren() == null) {
                parent.setChildren(new ArrayList<>());
            }
            parent.getChildren().add(node);
        }
        return roots;
    }

    // ==================== 最终生效权限 ====================

    @Override
    public EffectivePermissionRespVO getEffective(Long userId) {
        validateUserId(userId);
        RoleContext roleContext = loadRoleContext(userId);
        UserGrantPermissionSpi.PermissionSnapshot snapshot = userGrantPermissionSpi.getPermissionSnapshot(userId);

        // 一次性把所有相关菜单查出来：角色菜单 + 额外授予 + 显式拒绝
        Set<Long> menuIds = new LinkedHashSet<>(roleContext.roleMenuIds);
        menuIds.addAll(snapshot.getGrantedMenuIds());
        menuIds.addAll(snapshot.getDeniedMenuIds());
        Map<Long, MenuDO> menuMap = loadMenuMap(menuIds);

        EffectivePermissionRespVO resp = new EffectivePermissionRespVO();
        resp.setUserId(userId);
        resp.setSuperAdmin(roleContext.superAdmin);

        // 1. 角色权限明细
        Set<String> rolePermissions = new LinkedHashSet<>();
        List<EffectivePermissionRespVO.Item> fromRole = new ArrayList<>();
        for (Long menuId : roleContext.roleMenuIds) {
            MenuDO menu = menuMap.get(menuId);
            if (menu == null || !isButton(menu)) {
                continue;
            }
            rolePermissions.add(menu.getPermission());
            fromRole.add(item(menu, roleContext.roleNamesOf(menuId)));
        }
        resp.setFromRole(fromRole);

        // 2. 个体授予 / 显式拒绝明细
        List<EffectivePermissionRespVO.Item> granted = new ArrayList<>();
        Set<String> grantedPermissions = new LinkedHashSet<>();
        for (Long menuId : snapshot.getGrantedMenuIds()) {
            MenuDO menu = menuMap.get(menuId);
            if (menu == null) {
                continue;
            }
            grantedPermissions.add(menu.getPermission());
            granted.add(item(menu, null));
        }
        resp.setGranted(granted);

        List<EffectivePermissionRespVO.Item> denied = new ArrayList<>();
        Set<String> deniedPermissions = new LinkedHashSet<>();
        for (Long menuId : snapshot.getDeniedMenuIds()) {
            MenuDO menu = menuMap.get(menuId);
            if (menu == null) {
                continue;
            }
            deniedPermissions.add(menu.getPermission());
            denied.add(item(menu, null));
        }
        resp.setDenied(denied);

        // 3. 合并：角色 → 并入个体授予 → 剔除显式拒绝
        Set<String> effective = new TreeSet<>();
        if (Boolean.TRUE.equals(roleContext.superAdmin)) {
            // 超管走 *:*:*，不受显式拒绝影响：这里如实展示「他其实全都能做」，
            // 免得管理员以为「拒绝了成本，超管就看不到了」
            effective.addAll(loadAllButtonPermissions());
            resp.setRemovedByDeny(Collections.emptyList());
        } else {
            effective.addAll(rolePermissions);
            effective.addAll(grantedPermissions);
            Set<String> removedByDeny = new LinkedHashSet<>(rolePermissions);
            removedByDeny.retainAll(deniedPermissions);
            resp.setRemovedByDeny(new ArrayList<>(removedByDeny));
            effective.removeAll(deniedPermissions);
        }
        resp.setEffective(new ArrayList<>(effective));
        return resp;
    }

    // ==================== 角色上下文 ====================

    /**
     * 一个员工的角色上下文：哪些角色、角色带来了哪些菜单、是不是超管
     */
    private static final class RoleContext {
        private final boolean superAdmin;
        /** 角色带来的菜单编号（超管为空：超管的权限来自 *:*:*，不落 system_role_menu） */
        private final Set<Long> roleMenuIds;
        /** 菜单编号 → 带来它的角色名 */
        private final Map<Long, String> roleNames;

        private RoleContext(boolean superAdmin, Set<Long> roleMenuIds, Map<Long, String> roleNames) {
            this.superAdmin = superAdmin;
            this.roleMenuIds = roleMenuIds;
            this.roleNames = roleNames;
        }

        private String roleNamesOf(Long menuId) {
            if (superAdmin) {
                return "超级管理员（全部权限）";
            }
            return roleNames.get(menuId);
        }
    }

    private RoleContext loadRoleContext(Long userId) {
        Set<Long> roleIds = userGrantPermissionService.getUserRoleIdListByUserId(userId);
        if (CollUtil.isEmpty(roleIds)) {
            return new RoleContext(false, Collections.emptySet(), Collections.emptyMap());
        }
        // 只认启用的角色：底座判定权限时同样会 removeIf 掉停用角色
        List<RoleDO> roles = userGrantRoleService.getRoleList(roleIds);
        roles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus()));
        if (CollUtil.isEmpty(roles)) {
            return new RoleContext(false, Collections.emptySet(), Collections.emptyMap());
        }
        Set<Long> enabledRoleIds = convertSet(roles, RoleDO::getId);
        boolean superAdmin = userGrantRoleService.hasAnySuperAdmin(enabledRoleIds);
        if (superAdmin) {
            // 超管的菜单来自 *:*:*，读 system_role_menu 没有意义（那里根本没他的行）
            Set<Long> allMenuIds = convertSet(loadEnableMenuMap().values(), MenuDO::getId);
            return new RoleContext(true, allMenuIds, Collections.emptyMap());
        }
        Map<Long, String> roleNameMap = roles.stream()
                .filter(role -> role.getId() != null)
                .collect(Collectors.toMap(RoleDO::getId, role -> role.getName() == null ? "" : role.getName(),
                        (a, b) -> a, LinkedHashMap::new));
        Map<Long, String> roleNames = new LinkedHashMap<>();
        Set<Long> roleMenuIds = new LinkedHashSet<>();
        for (RoleMenuDO roleMenu : userGrantRoleMenuMapper.selectListByRoleId(enabledRoleIds)) {
            if (roleMenu.getMenuId() == null) {
                continue;
            }
            roleMenuIds.add(roleMenu.getMenuId());
            String name = roleNameMap.get(roleMenu.getRoleId());
            if (name == null || name.isEmpty()) {
                continue;
            }
            String exist = roleNames.get(roleMenu.getMenuId());
            roleNames.put(roleMenu.getMenuId(), exist == null ? name : exist + "、" + name);
        }
        return new RoleContext(false, roleMenuIds, roleNames);
    }

    // ==================== 组装 ====================

    private GrantCandidateRespVO toNode(MenuDO menu, RoleContext roleContext, Map<Long, Integer> configured) {
        GrantCandidateRespVO node = new GrantCandidateRespVO();
        node.setId(menu.getId());
        node.setName(menu.getName());
        node.setPermission(menu.getPermission());
        node.setType(menu.getType());
        boolean fromRole = roleContext.superAdmin || roleContext.roleMenuIds.contains(menu.getId());
        node.setFromRole(fromRole);
        node.setRoleNames(fromRole ? roleContext.roleNamesOf(menu.getId()) : null);
        node.setGrantType(configured.get(menu.getId()));
        return node;
    }

    private EffectivePermissionRespVO.Item item(MenuDO menu, String roleNames) {
        EffectivePermissionRespVO.Item item = new EffectivePermissionRespVO.Item();
        item.setPermission(menu.getPermission());
        item.setMenuName(menu.getName());
        item.setRoleNames(roleNames);
        return item;
    }

    private List<String> loadAllButtonPermissions() {
        return loadEnableMenuMap().values().stream()
                .filter(this::isButton)
                .map(MenuDO::getPermission)
                .filter(Objects::nonNull)
                .sorted()
                .collect(Collectors.toList());
    }

    // ==================== 基础查询 ====================

    private boolean isButton(MenuDO menu) {
        return MenuTypeEnum.BUTTON.getType().equals(menu.getType())
                && menu.getPermission() != null && !menu.getPermission().isEmpty();
    }

    /** 全部启用菜单（目录/菜单/按钮），key = 菜单编号 */
    private Map<Long, MenuDO> loadEnableMenuMap() {
        List<MenuDO> menus = userGrantMenuMapper.selectList();
        if (CollUtil.isEmpty(menus)) {
            return Collections.emptyMap();
        }
        return menus.stream()
                .filter(menu -> CommonStatusEnum.ENABLE.getStatus().equals(menu.getStatus()))
                .collect(Collectors.toMap(MenuDO::getId, menu -> menu, (a, b) -> a, LinkedHashMap::new));
    }

    private Map<Long, MenuDO> loadMenuMap(Set<Long> menuIds) {
        if (CollUtil.isEmpty(menuIds)) {
            return Collections.emptyMap();
        }
        List<MenuDO> menus = userGrantMenuMapper.selectList(MenuDO::getId, menuIds);
        if (CollUtil.isEmpty(menus)) {
            return Collections.emptyMap();
        }
        return menus.stream().collect(Collectors.toMap(MenuDO::getId, menu -> menu, (a, b) -> a, LinkedHashMap::new));
    }

    /** 把菜单自身和它的祖先链（菜单 → 目录）加进 relevant，深度最多三级，不做递归防环 */
    private void addWithAncestors(MenuDO menu, Map<Long, MenuDO> menuMap, Map<Long, MenuDO> relevant) {
        MenuDO current = menu;
        for (int depth = 0; depth < 4 && current != null; depth++) {
            if (relevant.putIfAbsent(current.getId(), current) != null) {
                return;
            }
            Long parentId = current.getParentId();
            current = parentId == null || MenuDO.ID_ROOT.equals(parentId) ? null : menuMap.get(parentId);
        }
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw exception(USER_GRANT_USER_ID_INVALID);
        }
    }

}
