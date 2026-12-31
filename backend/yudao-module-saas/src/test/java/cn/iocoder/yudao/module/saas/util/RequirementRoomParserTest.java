/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 需求确认单房间解析：只提取明确项，解析不到就留空，不臆造房间。
 */
class RequirementRoomParserTest {

    @Test
    @DisplayName("rooms 用常见分隔符列出明确房间：去编号、去重、跳过待定项")
    void parseRoomsList() {
        List<String> rooms = RequirementRoomParser.parse("1.客厅、主卧 / 主卧；次卧, 待定；按实际 2.书房", "三室两厅一卫");
        assertEquals(List.of("客厅", "主卧", "次卧", "书房"), rooms);
    }

    @Test
    @DisplayName("rooms 为空或不可解析时按户型计数生成明确出现的房间，不凭空补厨房")
    void parseHouseTypeWithoutRooms() {
        assertEquals(List.of("主卧", "次卧1", "次卧2", "客厅", "餐厅", "主卫", "次卫"),
                RequirementRoomParser.parse("", "三室两厅两卫"));
        assertEquals(List.of("主卧", "次卧", "客厅", "卫生间"),
                RequirementRoomParser.parse(null, "两室一厅一卫"));
        assertEquals(List.of("主卧", "次卧1", "次卧2", "次卧3", "客厅", "餐厅", "厨房"),
                RequirementRoomParser.parse("按实际", "4室2厅1厨"));
    }

    @Test
    @DisplayName("房间清单与户型都识别不了 → 返回空列表，由设计器人工处理")
    void unparseableReturnsEmpty() {
        assertTrue(RequirementRoomParser.parse("待定", "待定").isEmpty());
        assertTrue(RequirementRoomParser.parse("客户希望在入住前完成全屋智能灯光场景", "个性化需求").isEmpty());
        assertTrue(RequirementRoomParser.parse(null, null).isEmpty());
    }

    @Test
    @DisplayName("户型中文数字与阿拉伯数字都支持；超过上限截断")
    void parseNumbersAndLimit() {
        assertEquals(List.of("主卧", "次卧", "客厅", "卫生间"),
                RequirementRoomParser.parse(null, "2室1厅1卫"));
        StringBuilder many = new StringBuilder();
        for (int i = 1; i <= 25; i++) {
            if (i > 1) many.append('/');
            many.append("房间").append(i);
        }
        assertEquals(20, RequirementRoomParser.parse(many.toString(), null).size());
    }
}