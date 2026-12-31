/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import java.util.List;

/**
 * 交付册视觉主题
 *
 * <p>只定「底色 / 文字 / 强调色」三组值，不做渐变、不做发光 ——
 * 册子是给客户看的交付文件，不是宣传页。五套都是低饱和，打印成黑白也不糊。
 *
 * <p>深色两套（C / D）留给「先看效果图、再谈方案」的场合；
 * 打印与客户自行保存的 PDF 默认走浅色，省墨也更接近纸面观感。
 */
public final class PlanDocTheme {

    /**
     * @param bg      页面底色
     * @param surface 卡片/区块底色
     * @param text    主文字
     * @param sub     次级文字
     * @param accent  强调色（标题线、编号、关键数字）
     * @param dark    是否深色主题（前端据此切深色排版，不靠猜亮度）
     */
    public record Theme(String key, String name, String desc,
                        String bg, String surface, String text, String sub, String accent,
                        boolean dark) {
    }

    public static final String DEFAULT_KEY = "A";

    /*
     * 次级文字(sub)与强调色(accent)必须对「卡片底色 surface」达到 4.5:1
     * （WCAG AA 正文门槛）——客户是拿这份 PDF 直接看的，手机上更吃亏。
     * 此前实测修正：B sub 4.16→4.67、B accent 3.98→4.77、
     * D sub 4.38→4.87、E sub 4.00→4.55。A/C 原本就达标（4.55/5.64、6.26/5.00）。
     * 改色值前先用对比度公式验一遍，别再凭眼睛调。
     */
    private static final List<Theme> ALL = List.of(
            new Theme("A", "素白", "白底深灰字，最通用，打印最省墨",
                    "#FFFFFF", "#F7F8FA", "#1F2328", "#6B7280", "#2F6F4E", false),
            new Theme("B", "暖砂", "米白底暖褐字，居家氛围，适合住宅项目",
                    "#FDFBF7", "#F5F0E8", "#262220", "#746A5D", "#9A5A32", false),
            new Theme("C", "深灰", "深底浅字，展厅与方案评审用",
                    "#14171A", "#1E2226", "#E8EAED", "#9AA3AD", "#4C8DFF", true),
            new Theme("D", "藏青", "浅灰底深蓝字，工程与公建项目",
                    "#F7F8FA", "#EDF0F4", "#1B2430", "#606975", "#2E4E7E", false),
            new Theme("E", "黑白", "纯黑白，杂志排版感，适合极简风格提案",
                    "#FFFFFF", "#F2F2F2", "#111111", "#6E6E6E", "#111111", false)
    );

    private PlanDocTheme() {
    }

    public static List<Theme> all() {
        return ALL;
    }

    public static Theme of(String key) {
        if (key != null) {
            for (Theme theme : ALL) {
                if (theme.key().equalsIgnoreCase(key.trim())) {
                    return theme;
                }
            }
        }
        return ALL.get(0);
    }
}
