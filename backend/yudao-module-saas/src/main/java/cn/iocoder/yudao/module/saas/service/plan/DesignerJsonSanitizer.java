/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把设计器原始 JSON 裁剪成「只含几何、不含经营信息」的版本。
 *
 * <p>为什么必须裁：设计器 schema 里有 prices(单价)/comments(批注)/measures(测量备注)
 * 这些键，且 name 是门店自由命名的（常见写法是「张总-大锅小区3栋-2801」）。
 * 分享接口是 @PermitAll 免登录的，链接会被转发到业主群 ——
 * 同一份响应里 customerName 已经被剥了，designer_json.name 却会把同样信息又送出去。
 *
 * <p>为什么不能直接置 null：客户页 plan-view 需要这份正文注入设计器 localStorage 渲染 3D。
 *
 * <p>失败策略：解析失败或不是对象时返回 null（让前端走「无设计器数据」分支），
 * 绝不把未裁剪的原文透传出去。
 */
@Slf4j
public class DesignerJsonSanitizer {

    /**
     * 白名单：只保留渲染 3D 需要的几何数据。
     *
     * <p>用白名单而不是黑名单 —— 设计器以后加一个 {@code invoices} 之类的键，
     * 黑名单会默默放行，白名单只会少给一个字段（页面顶多缺块，不会泄漏）。
     */
    private static final String[] KEEP_KEYS = {
            "version", "height", "phase", "nodes", "walls", "openings",
            "furniture", "structs", "beams", "rooms", "voids"
    };

    /**
     * 家具项的字段白名单（与前端 {@code PlanFurniture} 契约一致）
     *
     * <p>{@link #KEEP_KEYS} 只裁到顶层 —— {@code furniture} 这个数组里的每一项是原样透传的。
     * 设计器 schema 还在加字段，家具项以后完全可能带上 {@code price}（单价）或
     * {@code comment}（「张总家」这类批注）。当前字段不敏感，但这条通道是漏的，
     * 所以在出口按白名单逐件重建：只留渲染 3D 真正要用的几何，其余一律不带。
     *
     * <p>顺序有意义：输出 JSON 的键序跟着这份列表走，方便比对与排查。
     */
    private static final List<String> FURNITURE_KEEP = Arrays.asList(
            "id", "key", "type", "name", "w", "d", "h", "color", "x", "y", "rot", "quad");

    private DesignerJsonSanitizer() {
    }

    /**
     * 裁剪设计器 JSON
     *
     * @param raw 设计器原始 JSON（可为 null / 空串）
     * @return 只含几何键的 JSON；原始内容不可解析或不是对象时返回 null
     */
    public static String sanitize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            // parseMap 对数组/标量/非法 JSON 一律返回 null —— 正好是我们想要的「不是对象」
            Map<String, Object> source = JsonUtils.parseMap(raw);
            if (source == null) {
                log.warn("[DesignerJsonSanitizer] 设计器 JSON 无法解析为对象，已置空，length={}", raw.length());
                return null;
            }
            Map<String, Object> kept = new LinkedHashMap<>();
            for (String key : KEEP_KEYS) {
                if (source.containsKey(key)) {
                    Object value = source.get(key);
                    // furniture 是数组，顶层白名单管不到数组里的每个元素，单独再裁一层
                    kept.put(key, "furniture".equals(key) ? keepFurnitureItems(value) : value);
                }
            }
            // 白名单一个都没命中，说明这不是我们认识的平面方案格式（如整栋楼格式）。
            // 返回 "{}" 会让客户页以为「有数据」再解析出空方案，交给它「无数据」分支更诚实。
            if (kept.isEmpty()) {
                log.warn("[DesignerJsonSanitizer] 设计器 JSON 不含任何几何键，已置空，length={}", raw.length());
                return null;
            }
            return JsonUtils.toJsonString(kept);
        } catch (Exception e) {
            // 宁可让前端走「无设计器数据」分支，也不能把未裁剪的原文透传出去
            log.warn("[DesignerJsonSanitizer] 设计器 JSON 裁剪失败，已置空，length={}", raw.length(), e);
            return null;
        }
    }

    /**
     * 只裁 {@code furniture_json} 这一份独立家具清单（分享接口的另一个出口）
     *
     * <p>{@link #sanitize} 管的是 designer_json 里的 furniture 节点；
     * 户型图还有一列 furniture_json 是「整段数组原样存档」的（见
     * {@code PlanDesignerServiceImpl} 的导入逻辑），以前是原样下发的。
     * 两条通道必须用同一套白名单，否则堵了一条漏另一条。
     *
     * <p>失败策略与 {@link #sanitize} 一致：解析不了或不是数组就返回 null。
     * 这里<b>不</b>兜底返回原文 —— 原文恰恰是可能带价格/批注的那份，
     * 而前端 {@code parseFurniture} 对非数组本来就返回 {@code []}，
     * 兜底原文没有任何功能收益，只会把要堵的口子留着。
     */
    public static String stripFurnitureArray(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        Object parsed = JsonUtils.parseObjectQuietly(raw, Object.class);
        if (!(parsed instanceof List)) {
            log.warn("[DesignerJsonSanitizer] 家具 JSON 不是数组，已置空，length={}", raw.length());
            return null;
        }
        return JsonUtils.toJsonString(keepFurnitureItems(parsed));
    }

    /**
     * 家具数组按白名单逐件重建
     *
     * <p>不是数组返回空数组、单项不是对象直接丢弃：前端契约要求每项都是对象，
     * 留着标量既渲染不出来，也绕过了白名单。
     */
    private static List<Object> keepFurnitureItems(Object value) {
        if (!(value instanceof List)) {
            log.warn("[DesignerJsonSanitizer] furniture 不是数组，已置空");
            return new ArrayList<>();
        }
        List<?> source = (List<?>) value;
        List<Object> kept = new ArrayList<>(source.size());
        for (Object item : source) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<?, ?> src = (Map<?, ?>) item;
            Map<String, Object> keep = new LinkedHashMap<>();
            for (String key : FURNITURE_KEEP) {
                if (src.containsKey(key)) {
                    keep.put(key, src.get(key));
                }
            }
            kept.add(keep);
        }
        return kept;
    }
}
