/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.ha;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 虚拟设备语义单测：只测纯函数 {@link HaVirtualDeviceService#applyService}，不连库、不起 Spring。
 *
 * <p>这些断言对着真 HA 的行为写：
 * light 的 brightness 是 0~255、cover 的 state 只有 open/closed、climate 的 state 跟 hvac_mode 走。
 */
class HaVirtualDeviceServiceTest {

    private static JsonNode data(String json) {
        return JsonUtils.parseTree(json);
    }

    private static Map<String, Object> newAttrs() {
        return new LinkedHashMap<>();
    }

    private static int intAttr(Map<String, Object> attrs, String key) {
        return ((Number) attrs.get(key)).intValue();
    }

    @Test
    void lightTurnOnByPctWritesBrightnessIn0To255() {
        Map<String, Object> attrs = newAttrs();
        String state = HaVirtualDeviceService.applyService("light", "turn_on",
                data("{\"brightness_pct\":80}"), "off", attrs);

        assertEquals("on", state);
        assertEquals(204, intAttr(attrs, "brightness"));
        assertEquals(80, intAttr(attrs, "brightness_pct"));
        System.out.println("[assert] light.turn_on {brightness_pct:80} → state=" + state + " " + attrs);
    }

    @Test
    void lightTurnOnByBrightnessConvertsBackToPct() {
        Map<String, Object> attrs = newAttrs();
        HaVirtualDeviceService.applyService("light", "turn_on",
                data("{\"brightness\":204}"), "off", attrs);

        assertEquals(204, intAttr(attrs, "brightness"));
        assertEquals(80, intAttr(attrs, "brightness_pct"));
        System.out.println("[assert] light.turn_on {brightness:204} → " + attrs);
    }

    @Test
    void lightBrightnessClampedAndColorTempDerivesMired() {
        Map<String, Object> attrs = newAttrs();
        HaVirtualDeviceService.applyService("light", "turn_on",
                data("{\"brightness_pct\":150,\"color_temp_kelvin\":3000}"), "off", attrs);

        // pct 越界夹到 100 → brightness 255（不是 382）
        assertEquals(100, intAttr(attrs, "brightness_pct"));
        assertEquals(255, intAttr(attrs, "brightness"));
        // 真 HA 同时有 kelvin 和 mired
        assertEquals(3000, intAttr(attrs, "color_temp_kelvin"));
        assertEquals(333, intAttr(attrs, "color_temp"));
        System.out.println("[assert] light.turn_on {brightness_pct:150,color_temp_kelvin:3000} → " + attrs);
    }

    @Test
    void coverPositionZeroIsClosedAndMiddleIsOpen() {
        Map<String, Object> closedAttrs = newAttrs();
        String closed = HaVirtualDeviceService.applyService("cover", "set_cover_position",
                data("{\"position\":0}"), "open", closedAttrs);
        assertEquals("closed", closed);
        assertEquals(0, intAttr(closedAttrs, "current_position"));

        Map<String, Object> midAttrs = newAttrs();
        String mid = HaVirtualDeviceService.applyService("cover", "set_cover_position",
                data("{\"position\":60}"), "closed", midAttrs);
        assertEquals("open", mid);
        assertEquals(60, intAttr(midAttrs, "current_position"));
        System.out.println("[assert] cover.set_cover_position {position:0} → state=" + closed
                + " " + closedAttrs + "；{position:60} → state=" + mid + " " + midAttrs);
    }

    @Test
    void coverOpenCloseAndToggleUseHaState() {
        Map<String, Object> attrs = newAttrs();
        assertEquals("open", HaVirtualDeviceService.applyService("cover", "open_cover", null, "closed", attrs));
        assertEquals(100, intAttr(attrs, "current_position"));

        attrs = newAttrs();
        assertEquals("closed", HaVirtualDeviceService.applyService("cover", "close_cover", null, "open", attrs));
        assertEquals(0, intAttr(attrs, "current_position"));

        attrs = newAttrs();
        attrs.put("current_position", 60);
        assertEquals("closed", HaVirtualDeviceService.applyService("cover", "toggle", null, "open", attrs));
        assertEquals(0, intAttr(attrs, "current_position"));
        System.out.println("[assert] cover open/close/toggle → open=100 / closed=0 / toggle(60)=closed");
    }

    @Test
    void climateKeepsCurrentTemperatureAndClampsTarget() {
        Map<String, Object> attrs = newAttrs();
        attrs.put("current_temperature", 24.5);
        attrs.put("temperature", 26.0);
        attrs.put("hvac_mode", "cool");

        String state = HaVirtualDeviceService.applyService("climate", "set_temperature",
                data("{\"temperature\":40}"), "cool", attrs);
        assertEquals("cool", state);
        assertEquals(35.0, ((Number) attrs.get("temperature")).doubleValue(), 0.001);
        assertEquals(24.5, ((Number) attrs.get("current_temperature")).doubleValue(), 0.001);

        String offState = HaVirtualDeviceService.applyService("climate", "turn_off", data("{}"), "cool", attrs);
        assertEquals("off", offState);
        assertEquals("off", attrs.get("hvac_mode"));

        String onState = HaVirtualDeviceService.applyService("climate", "turn_on", data("{}"), "off", attrs);
        // 上次模式是 off → 真 HA 用 heat 兜底
        assertEquals("heat", onState);
        System.out.println("[assert] climate set_temperature 40→35.0（current_temperature 不变）、turn_off=off、turn_on=heat");
    }

    @Test
    void fanToggleAndPercentage() {
        assertEquals("off", HaVirtualDeviceService.applyService("fan", "toggle", null, "on", newAttrs()));

        Map<String, Object> attrs = newAttrs();
        assertEquals("on", HaVirtualDeviceService.applyService("fan", "set_percentage",
                data("{\"percentage\":66}"), "off", attrs));
        assertEquals(66, intAttr(attrs, "percentage"));
        System.out.println("[assert] fan toggle on→off；set_percentage 66 → percentage=66 state=on");
    }

    @Test
    void emptyOrMissingDataDoesNotThrow() {
        assertDoesNotThrow(() -> HaVirtualDeviceService.applyService("light", "turn_on", data("{}"), "off", newAttrs()));
        assertDoesNotThrow(() -> HaVirtualDeviceService.applyService("light", "turn_on", null, "off", newAttrs()));
        assertDoesNotThrow(() -> HaVirtualDeviceService.applyService("cover", "set_cover_position", null, "open", newAttrs()));
        assertDoesNotThrow(() -> HaVirtualDeviceService.applyService(null, null, null, "off", newAttrs()));

        Map<String, Object> attrs = newAttrs();
        String state = HaVirtualDeviceService.applyService("light", "turn_on", data("{}"), "off", attrs);
        assertEquals("on", state);
        assertTrue(attrs.isEmpty());
        System.out.println("[assert] 空 data / null data / null domain 均不抛异常，且不改无关键");
    }

    @Test
    void unknownEntityServiceIsNoopAndSceneIsSuccess() {
        Map<String, Object> attrs = newAttrs();
        assertEquals("on", HaVirtualDeviceService.applyService("scene", "turn_on", null, "on", attrs));
        assertTrue(attrs.isEmpty());

        assertEquals("on", HaVirtualDeviceService.applyService("switch", "set_x", null, "on", newAttrs()));
        System.out.println("[assert] scene.turn_on 不改状态；未知 service 保持原状态");
    }

    @Test
    void climateSetHvacModeNormalizesAttrAndState() {
        Map<String, Object> attrs = newAttrs();
        String state = HaVirtualDeviceService.applyService("climate", "set_hvac_mode",
                data("{\"hvac_mode\":\" Heat \"}"), "cool", attrs);

        // state 与 attributes.hvac_mode 必须是同一个归一化后的值，否则下游按 state 匹配不到模式
        assertEquals("heat", state);
        assertEquals("heat", attrs.get("hvac_mode"));
        System.out.println("[assert] climate.set_hvac_mode {\" Heat \"} → state=" + state
                + " attrs.hvac_mode=" + attrs.get("hvac_mode"));
    }

    @Test
    void fanTurnOnWithZeroPercentageTurnsOff() {
        Map<String, Object> attrs = newAttrs();
        String state = HaVirtualDeviceService.applyService("fan", "turn_on",
                data("{\"percentage\":0}"), "on", attrs);

        // 真 HA：percentage=0 等价于关机
        assertEquals("off", state);
        assertEquals(0, intAttr(attrs, "percentage"));
        System.out.println("[assert] fan.turn_on {percentage:0} → state=" + state
                + " attrs=" + attrs);
    }
}
