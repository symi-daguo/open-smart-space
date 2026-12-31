/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 交付册页型
 *
 * <p><b>页型分两类，这是与「全是可编辑文案」的做法最大的不同：</b>
 *
 * <ul>
 *   <li><b>数据页</b>（空间 / 场景 / 设备 / 户型）：正文由系统按当前点位与设备实时装配，
 *       只允许改标题。理由很直白 —— 加一个点位就得手动去改册子文案，人一定会忘；
 *       忘了之后册子和图纸对不上，而且这种不一致不报错，只有客户当场翻到才发现。</li>
 *   <li><b>文案页</b>（封面 / 概览 / 需求 / 报价 / 交付）：标题、正文、要点都可编辑，
 *       生成的是初稿，门店自己改。</li>
 * </ul>
 */
public final class PlanDocPageType {

    public static final String COVER = "cover";
    public static final String OVERVIEW = "overview";
    public static final String NEEDS = "needs";
    public static final String SPACES = "spaces";
    public static final String SCENES = "scenes";
    public static final String DEVICES = "devices";
    public static final String FLOORPLAN = "floorplan";
    public static final String QUOTE = "quote";
    public static final String DELIVERY = "delivery";

    /** 页型 → 中文名（顺序即册子默认页序） */
    private static final Map<String, String> LABELS = new LinkedHashMap<>();

    /** 数据页：正文由系统装配，只允许改标题 */
    private static final Set<String> DATA_PAGES = new LinkedHashSet<>();

    static {
        LABELS.put(COVER, "封面");
        LABELS.put(OVERVIEW, "方案概览");
        LABELS.put(NEEDS, "需求与响应");
        LABELS.put(SPACES, "空间规划");
        LABELS.put(SCENES, "核心场景");
        LABELS.put(DEVICES, "设备清单");
        LABELS.put(FLOORPLAN, "户型与点位");
        LABELS.put(QUOTE, "报价与口径");
        LABELS.put(DELIVERY, "落地交付");

        DATA_PAGES.add(SPACES);
        DATA_PAGES.add(SCENES);
        DATA_PAGES.add(DEVICES);
        DATA_PAGES.add(FLOORPLAN);
    }

    /** 数据页副标题：一句话说清这一页看什么，只维护这一份 */
    private static final java.util.Map<String, String> DATA_PAGE_SUBTITLES = java.util.Map.of(
            SPACES, "每个空间配了什么",
            SCENES, "点一下会发生的动作顺序",
            DEVICES, "按设备类型分组",
            FLOORPLAN, "图上编号与清单一一对应");

    private PlanDocPageType() {
    }

    public static String label(String type) {
        return LABELS.getOrDefault(type, type);
    }

    public static boolean isDataPage(String type) {
        return DATA_PAGES.contains(type);
    }

    public static boolean isValid(String type) {
        return LABELS.containsKey(type);
    }

    /**
     * 数据页的默认副标题
     *
     * <p><b>为什么要有这个</b>：数据页不可编辑，副标题由生成器给。
     * 但保存册子时 `sanitize` 会把这些字段清成 null（想法是「跟着页型走，不存库」），
     * 而读取时没人补回来 —— 结果是**用户保存一次册子，户型页就少了
     * 「图上编号与清单一一对应」这行说明**，客户不知道图上的编号是干什么的。
     *
     * <p>所以现在两处都管：保存时保留原值，读取时为空就按页型补。
     * 文案只在这里维护一份，生成器和装配器都调它。
     */
    public static String defaultSubtitle(String type) {
        return DATA_PAGE_SUBTITLES.getOrDefault(type, "");
    }

    /**
     * 数据页的默认说明段
     *
     * <p>只有户型页有 —— 它是唯一需要「教客户怎么用这张图」的页：
     * 图上是编号圆点，右边是清单，不说明一句客户不知道要对号。
     *
     * <p>「没有户型图」那种文案不放这里：那种情况页面直接被隐藏
     * （`enabled=false`），客户根本看不到这一页，写了也用不上。
     */
    public static String defaultBody(String type) {
        if (FLOORPLAN.equals(type)) {
            return "图中编号对应下方点位清单，可按编号在现场对位。";
        }
        return "";
    }

    /** 默认页序 */
    public static List<String> defaultOrder() {
        return List.copyOf(LABELS.keySet());
    }
}
