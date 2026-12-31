/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import java.util.Set;

/**
 * 产品 → 设备域（同 HA 的 domain）
 *
 * <b>为什么需要这一层</b>
 *   点位上的「这个产品能不能绑 HA 实体、绑上之后能下发什么」，取决于它是什么设备域。
 *   以前这件事是前端按产品名关键词猜的（名字里有「灯」就当灯），有两个问题：
 *   <ol>
 *     <li>产品改名就失效 —— 「3164款筒灯套装」改成「3164 款筒灯」还能命中，
 *         改成「嵌入式照明 3164」就猜不到了，点位静默退化成开关；</li>
 *     <li>猜不出来的只能用开关兜底，于是灯没有亮度滑杆、窗帘没有开合滑杆，
 *         用户会以为功能缺了。</li>
 *   </ol>
 *
 * <b>三级判定，从可信到兜底</b>
 *   <ol>
 *     <li><b>产品类目</b>（prd_category.device_domain）—— 数据驱动，最可信。
 *         类目在录产品时选定，之后产品怎么改名都不影响；</li>
 *     <li><b>点位类型</b>（plan_item.point_type）—— 设计师在图上放点时选的，语义明确；</li>
 *     <li><b>产品名关键词</b> —— 只为兼容早期没有类目和点位类型的数据，不做主路径。</li>
 *   </ol>
 *
 * <b>为什么域取值直接用 HA 的 domain 名</b>
 *   这样「产品能力」和「实体能力」是同一套词汇，绑定时可以直接比较
 *   （见 {@link #compatibility}），不需要再维护一张翻译表。
 */
public final class ProductDomainResolver {

    /** 只读域：不能下发控制，绑定时只用来读数值 */
    private static final Set<String> READ_ONLY = Set.of("sensor", "binary_sensor");

    /** 可控域 */
    private static final Set<String> CONTROLLABLE =
            Set.of("light", "switch", "fan", "cover", "climate", "media_player", "lock");

    /**
     * 兼容等级：精确匹配
     *
     * <p>产品域与实体域相同，控制面板按产品域长控件，下发也走同一个域的服务。
     */
    public static final int COMPAT_EXACT = 2;

    /**
     * 兼容等级：可接受
     *
     * <p>HA 里同一件东西常有两种建模方式 —— 一盏智能灯可能暴露成 {@code light.xxx}
     * （能调光调色），也可能只是一个 {@code switch.xxx}（只能开关）。
     * 这种情况允许绑定，但要提示「能力会降级」，否则用户会发现绑完没有亮度滑杆。
     */
    public static final int COMPAT_ACCEPTABLE = 1;

    /** 兼容等级：不兼容 */
    public static final int COMPAT_NONE = 0;

    private ProductDomainResolver() {
    }

    /**
     * 解析点位的设备域
     *
     * @param categoryDomain 产品类目上配的设备域，可为空
     * @param pointType      点位类型：1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他
     * @param productName    产品名，仅作最后兜底
     * @return 设备域；都无法判定时返回 switch（最保守的可控域）
     */
    public static String resolve(String categoryDomain, Integer pointType, String productName) {
        String fromCategory = normalize(categoryDomain);
        if (fromCategory != null) {
            return fromCategory;
        }
        String fromPointType = ofPointType(pointType);
        if (fromPointType != null) {
            return fromPointType;
        }
        return guessByName(productName);
    }

    /**
     * 点位类型 → 设备域
     *
     * <p>类型 2（开关）、7（面板）、8（其他）都归 switch：
     * 它们本来就没有更细的语义，归 switch 至少能给出「开关」控制。
     */
    public static String ofPointType(Integer pointType) {
        if (pointType == null) {
            return null;
        }
        return switch (pointType) {
            case 1 -> "light";
            case 4 -> "sensor";
            case 5 -> "cover";
            case 6 -> "climate";
            case 2, 3, 7, 8 -> "switch";
            default -> null;
        };
    }

    /**
     * 产品名兜底
     *
     * <p>只在既没有类目配置、也没有点位类型时走这条路。顺序有讲究：
     * 先判「窗」再判「灯」，因为「窗帘灯带」这类组合名要按窗帘算 ——
     * 灯带是装在窗帘盒里的，主功能还是窗帘。
     */
    private static String guessByName(String productName) {
        String n = productName == null ? "" : productName;
        if (n.contains("帘")) {
            return "cover";
        }
        if (n.contains("空调") || n.contains("新风机") || n.contains("地暖") || n.contains("温控")) {
            return "climate";
        }
        if (n.contains("门锁") || n.contains("指纹锁")) {
            return "lock";
        }
        if (n.contains("音箱") || n.contains("音响") || n.contains("功放") || n.contains("播放器")) {
            return "media_player";
        }
        if (n.contains("传感") || n.contains("探测") || n.contains("报警") || n.contains("门磁")
                || n.contains("温湿度") || n.contains("摄像")) {
            return "sensor";
        }
        if (n.contains("灯") || n.contains("照明") || n.contains("射灯") || n.contains("筒灯")) {
            return "light";
        }
        return "switch";
    }

    /** 该域是否可下发控制（sensor / binary_sensor 只读） */
    public static boolean controllable(String domain) {
        return domain != null && CONTROLLABLE.contains(domain);
    }

    /** 该域是否只读 */
    public static boolean readOnly(String domain) {
        return domain != null && READ_ONLY.contains(domain);
    }

    /**
     * 判断「产品域」能否绑「实体域」，返回兼容等级
     *
     * <p>不硬拦：HA 的建模方式千差万别，硬拦会让用户明明有对应实体却绑不上。
     * 这里只给等级，前端把「可接受」标注出来（能力会降级），「不兼容」也允许绑
     * 但明确提示（比如把窗帘绑到温度传感器上，肯定是他选错了）。
     */
    public static int compatibility(String productDomain, String entityDomain) {
        String p = normalize(productDomain);
        String e = normalize(entityDomain);
        if (p == null || e == null) {
            return COMPAT_ACCEPTABLE;
        }
        if (p.equals(e)) {
            return COMPAT_EXACT;
        }
        // 灯 / 风扇 / 影音 在 HA 里常被简化成 switch：能开关但失去调光、调速、音量
        if (("light".equals(p) || "fan".equals(p) || "media_player".equals(p)) && "switch".equals(e)) {
            return COMPAT_ACCEPTABLE;
        }
        // 窗帘有时用两个 switch（开/关继电器）或一个 switch + 位置传感器
        if ("cover".equals(p) && "switch".equals(e)) {
            return COMPAT_ACCEPTABLE;
        }
        // 空调在部分网关下只暴露成 switch（只能开关，不能调温）
        if ("climate".equals(p) && "switch".equals(e)) {
            return COMPAT_ACCEPTABLE;
        }
        // 温湿度、门磁、人体这类在 HA 里常同时出现 sensor 与 binary_sensor
        if ("sensor".equals(p) && "binary_sensor".equals(e)) {
            return COMPAT_ACCEPTABLE;
        }
        if ("binary_sensor".equals(p) && "sensor".equals(e)) {
            return COMPAT_ACCEPTABLE;
        }
        return COMPAT_NONE;
    }

    private static String normalize(String domain) {
        if (domain == null) {
            return null;
        }
        String d = domain.trim().toLowerCase();
        return d.isEmpty() ? null : d;
    }
}
