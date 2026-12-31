/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.enums.DataScopeEnum;
import cn.iocoder.yudao.module.saas.service.system.DeptTreeService;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 数据范围工具：把「前端可传的 deptId」收束成「当前登录用户真正能看的范围」。
 *
 * <h3>为什么需要</h3>
 * 完整度审查 Must fix #1：全模块 {@code @DataPermission} 出现 0 次，
 * 各分页的 {@code deptId} 只是前端可传的普通查询条件，不传就返回全租户。
 * 后果是示例门店甲打开「我的客户」不传 ownerId 时拿到示例门店乙 30 条客户手机号，
 * 再点编辑把 ownerId 改成自己即完成抢单。
 *
 * <h3>为什么是「显式调用」而不是框架的 {@code @DataPermission}</h3>
 * 框架层 {@code yudao-spring-boot-starter-biz-data-permission} 确实存在且带测试，
 * 但它工作在 MyBatis 拦截器层，<b>全局改写 SQL</b>：所有 select 都会被拼上
 * {@code dept_id IN (...)} / 子查询。本项目有 19 条原生聚合看板 SQL
 * （DashboardMapper、StockMapper 等）以及大量 {@code @Select} 注解 SQL，
 * 这些 SQL 本来就有自己的 dept 口径和手写的 {@code deleted = 0}，
 * 全局改写的行为面太大 —— 改错的后果是「看板数字静默变小」，比不隔离更难查。
 *
 * <p>所以本需求明确选择「显式调用」：保持本类作为<b>统一入口</b>，
 * 业务分页在查询前显式调 {@link #applyDeptScope} 收束 dept 条件。
 * 将来若真要换成框架方案，只需要替换这一个类的实现，
 * 业务侧的调用点一行都不用动（这也是把逻辑集中在这里的唯一理由）。
 *
 * <h3>组织模型（已落地）</h3>
 * {@code system_dept} 已启用 parent_id 组织树，规则变成：
 * <ul>
 *   <li>超管（{@code ALL}）→ 传什么看什么，不传就看全租户</li>
 *   <li>普通用户（{@code DEPT_SUB}）→ 只能看「本部门 + 所有下级部门」；
 *       传了范围外的部门，静默收束回自己的子树</li>
 *   <li>仅本人（{@code SELF}）→ 只能看自己创建/负责的数据，按角色配置开启</li>
 * </ul>
 * 递归取下级由 {@code DeptTreeService.getDescendantIds} 的一条
 * {@code WITH RECURSIVE} 完成，同一请求内结果缓存在 {@link DeptScopeCache}。
 */
@Slf4j
@Component
public class DeptScopeUtils {

    /**
     * 超管角色 code，与 system_role 里的内置角色一致。
     *
     * <p>不能用「userId == 1」判断 —— 本项目的 super_admin 角色挂在 5 个账号上
     * （id 1 / 100 / 103 / 112 / 118，都是 system_role.code = 'super_admin'），
     * 只判 id=1 会让另外 4 个超管被当成普通店长，看不了全租户数据。
     */
    private static final String SUPER_ADMIN_ROLE = "super_admin";

    /**
     * 「仅本人」范围的角色 code，逗号分隔，来自配置 {@code saas.data-permission.self-scope-roles}。
     *
     * <p>为什么放配置而不是写死：SELF 是给「纯业务员」这类岗位用的，
     * 不同租户的岗位划分不一样，写死会把某家客户的岗位命名变成代码依赖。
     * 不配就是空集合，等于全项目只有 ALL / DEPT_SUB 两种范围（当前默认）。
     */
    private static volatile Set<String> selfScopeRoles = Collections.emptySet();

    /**
     * 静态工具持有 Spring Bean 的引用。
     *
     * <p>为什么不用构造注入：{@link #resolveScopeDeptId} 被 6 个域的 Service 以
     * 静态方式调用（{@code DeptScopeUtils.resolveScopeDeptId(...)}），改成实例方法
     * 要在每个 Service 里加一个依赖字段，改动面大且容易漏。
     * 这里用 setter 注入静态字段是 Spring 支持的标准做法。
     */
    private static SecurityFrameworkService securityFrameworkService;

    /** 组织树服务：唯一提供「本部门 + 所有下级」的地方 */
    private static DeptTreeService deptTreeService;

    /** 请求级缓存，避免同一请求内反复跑递归 CTE */
    private static DeptScopeCache scopeCache;

    @Autowired
    public void setSecurityFrameworkService(SecurityFrameworkService service) {
        DeptScopeUtils.securityFrameworkService = service;
    }

    @Autowired
    public void setDeptTreeService(DeptTreeService service) {
        DeptScopeUtils.deptTreeService = service;
    }

    @Autowired
    public void setScopeCache(DeptScopeCache cache) {
        DeptScopeUtils.scopeCache = cache;
    }

    @Autowired
    public void setSelfScopeRoles(@Value("${saas.data-permission.self-scope-roles:}") String csv) {
        if (csv == null || csv.isBlank()) {
            DeptScopeUtils.selfScopeRoles = Collections.emptySet();
            return;
        }
        DeptScopeUtils.selfScopeRoles = Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private DeptScopeUtils() {
    }

    /**
     * 解析本次查询应生效的部门范围（<b>单个</b> deptId 版本，保持向后兼容）
     *
     * <p>返回的是「范围的根部门」，调用方拿它去 mapper 里过
     * {@link #applyDeptScope} 展开成「根 + 所有下级」。
     * 5 个既有调用方（客户/方案/项目/采购单/凭证）都用这个签名，本方法不能删也不能改语义结构。
     *
     * @param requestDeptId 前端传来的 deptId，允许为 null
     * @return {@code null} 表示不限部门（仅超管 ALL 未传筛选）；
     *         未挂部门的非超管账号固定返回 {@code 0L}（dept 0 子树根）；
     *         否则为本次查询应该用的根部门 id
     */
    public static Long resolveScopeDeptId(Long requestDeptId) {
        DataScopeEnum scope = getCurrentScope();
        if (scope == DataScopeEnum.ALL) {
            // 超管：传什么用什么，不传就全租户。这是后台管理入口的正常行为。
            return requestDeptId;
        }
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (ownDeptId == null) {
            // 账号没挂部门：v1.1.2 收紧。原先按 requestDeptId 放行（null = 不限），
            // 等于没配部门的账号能看到全租户非空部门数据，与写入侧收紧口径相反。
            // 现固定收束到 dept 0 子树（与 applyScope / resolveRawScope 一致），
            // 自己新建的数据 dept_id 落 0 仍可见；跨部门数据不可见。
            if (requestDeptId != null) {
                log.warn("[resolveScopeDeptId] 用户 {} 未挂部门，请求 deptId={} 不在其范围，已收束到 dept=0 子树",
                        SecurityFrameworkUtils.getLoginUserId(), requestDeptId);
            } else {
                log.warn("[resolveScopeDeptId] 用户 {} 未挂部门，本次查询只按 dept=0 子树收束，请尽快补配部门",
                        SecurityFrameworkUtils.getLoginUserId());
            }
            return 0L;
        }
        if (requestDeptId == null) {
            // 关键分支：不传不等于不限，而是限定到自己部门（及其下级，由 applyDeptScope 展开）。
            return ownDeptId;
        }
        // 传的部门必须落在自己的子树里，否则收束回自己的部门。
        // 不抛 403 是有意的 —— 前端筛选框可能残留上一次的值，
        // 抛错会让用户以为页面坏了；收束的语义也正确（你只能看你的）。
        if (!getDescendantIdsCached(ownDeptId).contains(requestDeptId)) {
            log.warn("[resolveScopeDeptId] 用户 {}（dept={}）尝试查询 dept={}，不在其数据范围内，已收束到本部门",
                    SecurityFrameworkUtils.getLoginUserId(), ownDeptId, requestDeptId);
            return ownDeptId;
        }
        return requestDeptId;
    }

    /**
     * 原生 SQL / 动态 SQL 的范围描述符（v1.1.2）。
     *
     * <ul>
     *   <li>{@code deptIds}：可见部门 id 列表（自身 + 下级）；{@code null} 表示不限部门（仅超管 ALL）；</li>
     *   <li>{@code selfOnly}：是否「仅本人」（SELF 范围）；为 true 时 {@code ownerId} 为当前登录人 id；</li>
     *   <li>{@code ownerId}：SELF 范围下用于归属人列（owner_id / manager_id / salesman_id …）过滤的用户 id。</li>
     * </ul>
     *
     * <p>调用方按表是否有归属人列选择过滤条件：有归属人列的表在 SELF 下按 {@code ownerId} 收窄；
     * 没有归属人列的表，SELF 下必须走「安全默认」（SQL 拼 {@code 1 = 0} 不返回数据），
     * <b>不得退化成整部门子树</b>。</p>
     */
    public record RawScope(List<Long> deptIds, Long ownerId, boolean selfOnly) {
        static RawScope unlimited() {
            return new RawScope(null, null, false);
        }
    }

    /**
     * 原生 SQL / 动态 SQL 的范围解析入口（完整描述符版本）。
     *
     * <p>取代 v1.1.1 只返回部门列表的口径：SELF 不再退化为部门子树，而是带上 {@code selfOnly + ownerId}，
     * 由各 Mapper 按表语义选择归属人过滤；无归属人列的表在 SELF 下返回空集。</p>
     *
     * @return 非空描述符；超管时 deptIds=null 表示不限
     */
    public static RawScope resolveRawScope() {
        return resolveRawScope(null);
    }

    /**
     * 原生 SQL / 动态 SQL 的范围解析入口（带前端筛选部门）。
     *
     * @param requestDeptId 前端传来的 deptId，允许为 null
     * @return 非空范围描述符
     */
    public static RawScope resolveRawScope(Long requestDeptId) {
        DataScopeEnum scope = getCurrentScope();
        if (scope == DataScopeEnum.ALL) {
            // 超管：未传筛选部门 → 不限（deptIds=null）；传了 → 按该部门子树收束
            if (requestDeptId == null) {
                return RawScope.unlimited();
            }
            return new RawScope(ensureNonEmpty(getDescendantIdsCached(requestDeptId)), null, false);
        }
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (scope == DataScopeEnum.SELF) {
            // SELF：仅本人。归属人列由各 SQL 按表语义选择；无归属人列的表自行安全默认。
            // 不按部门子树收窄（v1.1.1 遗留口径，已在审计中收紧）。
            return new RawScope(null, currentUserId(), true);
        }
        if (ownDeptId == null) {
            // 账号未挂部门：与 applyScope 一致按 dept 0 子树收束，不放开全租户
            log.warn("[resolveRawScope] 用户 {} 未挂部门，本次查询只按 dept=0 子树收束，请尽快补配部门",
                    SecurityFrameworkUtils.getLoginUserId());
            return new RawScope(ensureNonEmpty(getDescendantIdsCached(0L)), null, false);
        }
        Long root = resolveScopeDeptId(requestDeptId);
        return new RawScope(ensureNonEmpty(getDescendantIdsCached(root == null ? ownDeptId : root)), null, false);
    }

    /**
     * 原生 SQL 的部门范围列表（向后兼容入口）。
     *
     * <p>等价于 {@link #resolveRawScope()} 的 {@code deptIds}；SELF 范围下返回 {@code null}
     * （SELF 不走部门 IN 条件，改由 {@code ownerId/selfOnly} 收窄）。</p>
     *
     * @return {@code null} 表示不限；否则为非空可见部门 id 列表
     */
    public static List<Long> resolveRawDeptScope() {
        return resolveRawDeptScope(null);
    }

    /**
     * 原生 SQL / 动态 SQL 的部门范围解析入口（带前端筛选部门，语义同 {@link #resolveScopeDeptId}）。
     *
     * @param requestDeptId 前端传来的 deptId，允许为 null
     * @return {@code null} 表示不限（超管未传筛选 / SELF）；否则为非空可见部门 id 列表
     */
    public static List<Long> resolveRawDeptScope(Long requestDeptId) {
        return resolveRawScope(requestDeptId).deptIds();
    }

    /**
     * 兜底：保证返回给 SQL 的部门列表非空。
     *
     * <p>递归树 / Bean 异常导致列表为空时，退化为只看 dept 0，绝不出空 {@code IN} 列表，
     * 也绝不能在这里返回 null 被上层翻译成「不加条件 = 全租户可见」。
     */
    private static List<Long> ensureNonEmpty(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.singletonList(0L);
        }
        return ids;
    }

    /**
     * 校验「这条数据是不是当前用户能动的」。
     *
     * <p>{@code updateById} 只按 id 更新，不校验归属 —— 这是抢单和跨店改单的根源。
     * 各域的 update / delete / 状态变更入口在写库前调一次。
     *
     * @param dataDeptId 数据行上的 dept_id
     * @throws IllegalArgumentException 越权时抛出，由各域转成自己的业务错误码
     */
    public static void assertSameDept(Long dataDeptId) {
        DataScopeEnum scope = getCurrentScope();
        if (scope == DataScopeEnum.ALL) {
            return;
        }
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (ownDeptId == null) {
            // 原先是「与查询侧保持一致：放行，靠日志发现」，这是个错误的一致性：
            // 查询侧收束成 dept IN (0) 是恒空（什么都看不到），写入侧放行却能往任意门店写。
            // 两边都错、方向还相反 —— 结果是一个没挂部门的账号能污染所有门店的客户和账目，
            // 而它自己连查都查不到，事后无从追查。
            // 改抛异常而不是放行：「没挂部门」是配置缺失，必须让人看见并去组织架构里补，
            // 不能表现成「操作成功」。错误信息要能直接指导解决。
            throw new IllegalArgumentException(
                    "当前账号未分配部门，无法修改数据。请联系管理员在「组织架构 → 用户管理」中为你配置所属部门");
        }
        if (dataDeptId == null) {
            // v1.1.2 收紧：历史空 dept_id 不再对非超管放行。
            // 原先为了让老数据能用而放行，等于空部门数据对所有非超管可见，抢单/越权读都能借道。
            // 空 dept 数据已由 backfill 脚本回填；残留空行属于配置缺失，必须暴露而不是静默放行。
            throw new IllegalArgumentException(
                    "该数据未归属门店（部门为空），请联系管理员回填部门后再操作");
        }
        // 升级点：原来只允许「完全相等」，现在允许「本部门 + 所有下级」。
        // 组织树落地后，总部的人必须能改下级门店的数据，否则等于把总部架空。
        if (!getDescendantIdsCached(ownDeptId).contains(dataDeptId)) {
            throw new IllegalArgumentException("无权操作其他门店的数据");
        }
    }

    /** 当前登录人是否超管 */
    public static boolean isSuperAdmin() {
        if (securityFrameworkService == null) {
            // 定时任务、启动期等无 Spring 上下文的场景：按「不是超管」处理，
            // 宁可收得紧一点，也不要因为在无上下文时放行而漏掉隔离。
            return false;
        }
        try {
            return securityFrameworkService.hasAnyRoles(SUPER_ADMIN_ROLE);
        } catch (Exception e) {
            // 无登录上下文时框架会抛异常（拿不到 userId），按非超管处理
            return false;
        }
    }

    /** 当前登录人 id，未登录返回 null（定时任务等无上下文场景） */
    public static Long currentUserId() {
        return SecurityFrameworkUtils.getLoginUserId();
    }

    /**
     * 当前登录人的数据范围，供 Controller 返回给前端决定按钮是否禁用
     *
     * <p>顺带说明一个刻意的取舍：超管判定仍然按 <b>角色 code</b>（{@code super_admin}），
     * 不是按 userId==1 —— 本项目的 super_admin 挂在 5 个账号上，
     * 只判 id=1 会让另外 4 个超管变成普通店长。
     */
    public static DataScopeEnum getCurrentScope() {
        if (isSuperAdmin()) {
            return DataScopeEnum.ALL;
        }
        if (!selfScopeRoles.isEmpty() && securityFrameworkService != null) {
            try {
                if (securityFrameworkService.hasAnyRoles(selfScopeRoles.toArray(new String[0]))) {
                    return DataScopeEnum.SELF;
                }
            } catch (Exception e) {
                // 无登录上下文，按默认范围处理
                log.debug("[getCurrentScope] 读取角色失败，按 DEPT_SUB 处理", e);
            }
        }
        return DataScopeEnum.DEPT_SUB;
    }

    /**
     * 把数据范围直接落到查询条件上（只按部门收束）
     *
     * <p>没有归属人列的表（大部分业务表）用这个；有 owner_id / applicant_id 这类列、
     * 且需要支持 SELF 范围的，用 {@link #applyScope} 的四参重载。
     *
     * @param wrapper       查询条件
     * @param deptColumn    dept_id 列，例如 {@code CustomerDO::getDeptId}
     * @param requestDeptId 前端/Service 收束后的根部门
     */
    public static <T> void applyDeptScope(LambdaQueryWrapperX<T> wrapper,
                                          SFunction<T, ?> deptColumn, Long requestDeptId) {
        applyScope(wrapper, deptColumn, null, requestDeptId);
    }

    /**
     * 把数据范围落到查询条件上（部门 + 可选归属人）
     *
     * <h3>三种范围分别怎么落</h3>
     * <ul>
     *   <li>ALL：传了部门 → 该部门及其下级；没传 → 不加条件（全租户）</li>
     *   <li>DEPT_SUB：一律加 {@code dept_id IN (本部门 + 下级)}；传范围外的部门会被静默收束</li>
     *   <li>SELF：有 ownerColumn 就按 {@code owner = 当前用户}；没有归属人列的表退化成本部门子树</li>
     * </ul>
     *
     * <p>注意「账号未挂部门」的分支：按 {@code dept_id = 0} 收束，既不放开全租户，
     * 也保证它们自己新建的数据（写入时 dept_id 落 0）照样看得见，
     * 并通过 warn 日志 + 组织架构页的「未分配部门人数」暴露出来。
     *
     * @param ownerColumn 归属人列（owner_id / applicant_id / creator 的 id 形态）。
     *                    没有归属人语义的表传 null
     */
    public static <T> void applyScope(LambdaQueryWrapperX<T> wrapper, SFunction<T, ?> deptColumn,
                                      SFunction<T, ?> ownerColumn, Long requestDeptId) {
        if (wrapper == null || deptColumn == null) {
            return;
        }
        DataScopeEnum scope = getCurrentScope();
        if (scope == DataScopeEnum.ALL) {
            if (requestDeptId != null) {
                // 超管也要按「部门及下级」展开：选了示例分公司，就该看到示例门店的数据
                wrapper.in(deptColumn, getDescendantIdsCached(requestDeptId));
            }
            return;
        }
        Long userId = currentUserId();
        if (scope == DataScopeEnum.SELF) {
            if (ownerColumn != null && userId != null) {
                wrapper.eq(ownerColumn, userId);
                return;
            }
            // SELF 且该表无归属人列：安全默认空集，不退化整部门子树（v1.1.2 收紧）。
            // 这类表（凭证/方案/采购/库存余额等）对 SELF 账号不开放看板/列表读。
            wrapper.apply("1 = 0");
            return;
        }
        Long ownDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (ownDeptId == null) {
            // 账号没挂部门：写入时 dept_id 落 0（见 PlanService.resolveDeptId 的兜底），
            // 所以这里按 dept 0 收束，而不是「不加条件」——
            // 不加条件等于任何没配部门的账号都能看到全租户的客户手机号，
            // 「没配部门」反而成了权限最大的人。按 0 收束既挡住了别人的数据，
            // 又不会挡住「刚建完看不到自己刚建的」。
            log.warn("[applyScope] 用户 {} 未挂部门，本次查询只按 dept=0 收束，请尽快补配部门",
                    SecurityFrameworkUtils.getLoginUserId());
            wrapper.in(deptColumn, getDescendantIdsCached(0L));
            return;
        }
        Long root = resolveScopeDeptId(requestDeptId);
        wrapper.in(deptColumn, getDescendantIdsCached(root == null ? ownDeptId : root));
    }

    /**
     * 「本部门 + 所有下级」的 id 列表（含自身），带请求级缓存
     *
     * <p>缓存实现在 {@link DeptScopeCache}（RequestScope）：同一请求内
     * Service 收束一次、Mapper 展开一次、统计再查一次，实际只打库一次。
     */
    public static List<Long> getDescendantIdsCached(Long deptId) {
        if (deptId == null) {
            return Collections.emptyList();
        }
        if (scopeCache != null) {
            try {
                List<Long> hit = scopeCache.getDescendants(deptId);
                if (hit != null) {
                    return hit;
                }
            } catch (Exception e) {
                // 无请求上下文（定时任务 / 启动期）：跳过缓存，直查
                log.trace("[getDescendantIdsCached] 无请求上下文，跳过缓存");
            }
        }
        List<Long> ids;
        if (deptTreeService == null) {
            // 极端情况：Bean 尚未注入。退化为「只看自己」。
            // 绝对不能退化成 null —— 上层会把它翻译成「不加条件」，等于全租户可见。
            ids = Collections.singletonList(deptId);
        } else {
            ids = new ArrayList<>(deptTreeService.getDescendantIds(deptId));
        }
        if (ids.isEmpty()) {
            ids = Collections.singletonList(deptId);
        }
        if (scopeCache != null) {
            try {
                scopeCache.putDescendants(deptId, ids);
            } catch (Exception e) {
                log.trace("[getDescendantIdsCached] 无请求上下文，结果不缓存");
            }
        }
        return ids;
    }
}
