package cn.iocoder.yudao.module.system.service.permission;

import lombok.Data;

import java.io.Serializable;
import java.util.Collections;
import java.util.Set;

/**
 * 员工个体授权的扩展点（SPI）
 *
 * <h3>为什么要有这个接口</h3>
 * 底座的权限模型是「用户 → 角色 → 菜单」三级，{@link PermissionService#hasAnyPermissions}
 * 只认角色。个体授权（{@code system_user_grant}）是自研表，落在 saas 模块，
 * system 模块不能反过来依赖 saas —— 所以在 system 侧只留一个空接口，
 * 由 saas 模块提供实现（{@code UserGrantPermissionSpiImpl}），找不到实现时就当没有个体授权。
 *
 * <h3>为什么返回「快照」而不是「判断结果」</h3>
 * {@link PermissionService#hasAnyPermissions} 一次要判多个权限串（{@code @ss.hasAnyPermission('a','b')}），
 * 每次判断都回查一次 DB 是浪费。快照把「这个人额外授予了哪些、明确拒绝了哪些」一次取全，
 * 调用方在内存里做集合运算即可；过期时间、租户隔离、缓存都在实现侧处理。
 *
 * <h3>返回语义</h3>
 * <ul>
 *   <li>{@link #getPermissionSnapshot} 不应返回 {@code null}；没有授权时返回 {@link PermissionSnapshot#empty()}</li>
 *   <li>只包含**未过期**且菜单仍启用（status=0）的授权行 —— 菜单被停用后残留的授权不该继续生效</li>
 *   <li>拒绝优先于授予：同一个权限串同时出现在两边的概率为 0（唯一索引保证），
 *       但调用方仍应先看拒绝集合</li>
 * </ul>
 */
public interface UserGrantPermissionSpi {

    /**
     * 获得某个员工当前有效的个体授权快照
     *
     * @param userId 员工编号（system_users.id）
     * @return 快照，不会为 null
     */
    PermissionSnapshot getPermissionSnapshot(Long userId);

    /**
     * 个体授权快照
     *
     * 同时保留 menuId 与 permission：判权限用权限串（{@code @PreAuthorize} 写的是串），
     * 登录时的菜单清单用 menuId（前端按菜单渲染按钮）。
     */
    @Data
    class PermissionSnapshot implements Serializable {

        /** 额外授予的菜单编号 */
        private Set<Long> grantedMenuIds = Collections.emptySet();

        /**
         * 额外授予的菜单编号 + 它们的祖先（菜单 / 目录）
         *
         * <p>只给「登录时的菜单清单」用，**不参与鉴权**（鉴权只看 {@link #grantedPermissions}）。
         * 为什么要带祖先：前端是按菜单树渲染路由和侧边栏的，只给一个按钮节点（type=3），
         * 它挂在哪个页面下面没人知道，入口根本不会出现 —— 表现为「给了但看不到」。
         * 带上祖先之后，被授权的页面会出现在侧边栏里，页面内其他按钮仍按各自的权限渲染。
         */
        private Set<Long> grantedMenuIdsWithAncestors = Collections.emptySet();

        /** 显式拒绝的菜单编号 */
        private Set<Long> deniedMenuIds = Collections.emptySet();

        /** 额外授予的权限串 */
        private Set<String> grantedPermissions = Collections.emptySet();

        /** 显式拒绝的权限串 */
        private Set<String> deniedPermissions = Collections.emptySet();

        /**
         * 没有配置任何个体授权
         *
         * 调用方用它跳过后续判断 —— 绝大多数员工都是这个情况，
         * 这个分支要足够便宜。
         */
        public boolean isEmpty() {
            return grantedMenuIds.isEmpty() && deniedMenuIds.isEmpty()
                    && grantedPermissions.isEmpty() && deniedPermissions.isEmpty();
        }

        public static PermissionSnapshot empty() {
            return new PermissionSnapshot();
        }
    }

}
