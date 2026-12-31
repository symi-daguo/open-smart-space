/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从需求确认单的 rooms / houseType 解析可明确识别的占位房间名。
 *
 * <p>只做保守解析：识别不了（如「待定」「按实际」「客户希望…」）就返回空列表，
 * 由方案设计器人工补充房间；不臆造客户未确认的房间。
 */
public final class RequirementRoomParser {

    private static final int MAX_ROOMS = 20;
    private static final int MAX_NAME_LENGTH = 20;

    private static final Pattern LEADING_INDEX =
            Pattern.compile("^(?:\\d+|[一二三四五六七八九十]+)[.、)）:：\\-]\\s*");
    private static final Pattern SPLIT =
            Pattern.compile("[,，、/／|｜;；+＋&＆\\n\\r\\t]|\\s+|以及|和|及|与");
    private static final Pattern ROOM_KEYWORDS =
            Pattern.compile("(?:客厅|餐厅|厨房|卧室|主卧|次卧|书房|阳台|卫生间|主卫|次卫|浴室|玄关|门厅|走廊|过道|"
                    + "衣帽间|储物间|儿童房|老人房|客房|影音室|茶室|棋牌室|健身房|办公室|会议室|接待区|大厅|"
                    + "工作区|休闲区|露台|花园|车库|设备间|洗衣房|保姆房|婴儿房|电竞房|宠物房|楼梯间|阁楼|庭院|"
                    + "厅|室|房|厨|卫|间|区|廊|台)");
    private static final Pattern HOUSE_TYPE_LIKE =
            Pattern.compile("^(?:\\d+|[一二两三四五六七八九十]+)\\s*(?:室|卧|卧室|房|厅|卫|卫生间|卫浴|厨|厨房).*");
    private static final Pattern INVALID_ROOM =
            Pattern.compile("(?:待定|暂无|未知|不详|不确定|待确认|未确认|按实际|以实际|面议|整套|全屋|按需|其他|无)");
    private static final Pattern COUNT_UNIT = Pattern.compile(
            "(\\d+|[一二两三四五六七八九十]+)\\s*(卧室|卫生间|卫浴|厨房|室|卧|房|厅|卫|厨)");

    private RequirementRoomParser() {
    }

    /**
     * @param rooms     需求确认单的房间清单（如「客厅 / 主卧 / 次卧 / 厨房」）
     * @param houseType 户型（如「三室两厅一卫」）
     * @return 去重后的占位房间名；解析不到返回空列表
     */
    public static List<String> parse(String rooms, String houseType) {
        List<String> fromRooms = parseRoomList(rooms);
        if (!fromRooms.isEmpty()) {
            return fromRooms;
        }
        // 户型字段偶尔也会直接写房间名，先按清单解析；「三室两厅」会被 HOUSE_TYPE_LIKE 排除后交给计数解析
        List<String> fromHouseTypeText = parseRoomList(houseType);
        if (!fromHouseTypeText.isEmpty()) {
            return fromHouseTypeText;
        }
        return parseHouseType(houseType);
    }

    private static List<String> parseRoomList(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String raw : SPLIT.split(text)) {
            if (result.size() >= MAX_ROOMS) {
                break;
            }
            String token = raw == null ? "" : raw.trim();
            if (token.isEmpty()) {
                continue;
            }
            token = LEADING_INDEX.matcher(token).replaceFirst("").trim();
            if (!isPlausibleRoomName(token)) {
                continue;
            }
            result.add(token);
        }
        return new ArrayList<>(result);
    }

    private static boolean isPlausibleRoomName(String token) {
        if (token.isEmpty() || token.length() > MAX_NAME_LENGTH) {
            return false;
        }
        if (INVALID_ROOM.matcher(token).find() || HOUSE_TYPE_LIKE.matcher(token).matches()) {
            return false;
        }
        // 仅接受中文 / 字母 / 数字及常见括注，避免把整句话当成房间
        if (!token.matches("^[\\u4e00-\\u9fa5A-Za-z0-9·()（）_\\-]+$")) {
            return false;
        }
        return ROOM_KEYWORDS.matcher(token).find();
    }

    private static List<String> parseHouseType(String houseType) {
        if (houseType == null || houseType.isBlank()) {
            return List.of();
        }
        int bedrooms = 0, halls = 0, bathrooms = 0, kitchens = 0;
        Matcher matcher = COUNT_UNIT.matcher(houseType);
        while (matcher.find()) {
            int count = parseNumber(matcher.group(1));
            if (count <= 0) {
                continue;
            }
            String unit = matcher.group(2);
            if ("室".equals(unit) || "卧".equals(unit) || "卧室".equals(unit) || "房".equals(unit)) {
                bedrooms = Math.max(bedrooms, count);
            } else if ("厅".equals(unit)) {
                halls = Math.max(halls, count);
            } else if ("卫".equals(unit) || "卫生间".equals(unit) || "卫浴".equals(unit)) {
                bathrooms = Math.max(bathrooms, count);
            } else if ("厨".equals(unit) || "厨房".equals(unit)) {
                kitchens = Math.max(kitchens, count);
            }
        }
        Set<String> result = new LinkedHashSet<>();
        if (bedrooms > 0) {
            result.add("主卧");
            for (int i = 2; i <= bedrooms && result.size() < MAX_ROOMS; i++) {
                result.add(bedrooms == 2 ? "次卧" : "次卧" + (i - 1));
            }
        }
        if (halls > 0 && result.size() < MAX_ROOMS) {
            result.add("客厅");
            if (halls >= 2 && result.size() < MAX_ROOMS) {
                result.add("餐厅");
            }
        }
        if (bathrooms > 0 && result.size() < MAX_ROOMS) {
            if (bathrooms == 1) {
                result.add("卫生间");
            } else {
                for (int i = 1; i <= bathrooms && result.size() < MAX_ROOMS; i++) {
                    result.add(i == 1 ? "主卫" : i == 2 ? "次卫" : "卫生间" + i);
                }
            }
        }
        if (kitchens > 0 && result.size() < MAX_ROOMS) {
            result.add("厨房");
        }
        return new ArrayList<>(result);
    }

    private static int parseNumber(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        if (text.matches("\\d+")) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        String s = text.replace('两', '二');
        int tenIndex = s.indexOf('十');
        if (tenIndex < 0) {
            return singleDigit(s);
        }
        int tens = tenIndex == 0 ? 1 : singleDigit(s.substring(0, tenIndex));
        int ones = tenIndex == s.length() - 1 ? 0 : singleDigit(s.substring(tenIndex + 1));
        if (tens <= 0 || ones < 0) {
            return 0;
        }
        return tens * 10 + ones;
    }

    private static int singleDigit(String s) {
        if (s == null || s.length() != 1) {
            return -1;
        }
        return switch (s.charAt(0)) {
            case '一' -> 1;
            case '二' -> 2;
            case '三' -> 3;
            case '四' -> 4;
            case '五' -> 5;
            case '六' -> 6;
            case '七' -> 7;
            case '八' -> 8;
            case '九' -> 9;
            default -> -1;
        };
    }
}