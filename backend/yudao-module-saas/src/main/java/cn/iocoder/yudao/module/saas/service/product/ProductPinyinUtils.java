/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.pinyin.PinyinUtil;

import java.util.Locale;

/**
 * 产品名称拼音工具：生成全拼与首字母（小写、去空格与符号）
 */
public final class ProductPinyinUtils {

    private ProductPinyinUtils() {
    }

    public static String[] parse(String name) {
        if (StrUtil.isBlank(name)) {
            return new String[]{null, null};
        }
        try {
            String spaced = PinyinUtil.getPinyin(name.trim(), " ");
            String full = normalize(spaced);
            String abbr = normalize(PinyinUtil.getFirstLetter(name.trim(), ""));
            return new String[]{StrUtil.emptyToNull(full), StrUtil.emptyToNull(abbr)};
        } catch (Throwable ex) {
            // 拼音引擎异常不能阻断产品保存/导入，退化为仅 ASCII 检索
            String fallback = normalize(name);
            return new String[]{StrUtil.emptyToNull(fallback), StrUtil.emptyToNull(fallback)};
        }
    }

    /** 小写并只保留字母与数字（兼容中文之外的英文/数字型号） */
    public static String normalize(String text) {
        if (text == null) {
            return null;
        }
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}