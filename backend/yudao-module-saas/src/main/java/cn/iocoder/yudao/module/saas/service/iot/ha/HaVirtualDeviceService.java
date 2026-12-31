/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.ha;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚拟设备执行器
 *
 * <p>当 HA 实例的地址是 {@code virtual://xxx} 时，设备控制与场景下发**不走 HTTP**，
 * 而是直接按 HA 的语义把状态算出来、写进 {@code iot_device}，
 * 然后像真的下发成功一样返回。
 *
 * <p><b>为什么需要这个</b>：
 * 现场没有 HA、或者 HA 的长期令牌过期时，整条链路（设备控制 → 状态回读 → 演示页动画 → 看板统计）
 * 全部卡在 401 上，功能一个都验不了。而这条链路的业务逻辑（权限、场景解析、
 * 参数校验、状态换算）恰恰是最需要验证的部分 —— 它们与「HA 到底通不通」无关。
 *
 * <p><b>边界说清楚</b>：
 * <ul>
 *   <li>只影响 `virtual://` 开头的实例，真实实例一行都不碰</li>
 *   <li>写的是真实业务表 {@code iot_device}，所以演示页、分享页、看板读到的都是这份状态</li>
 *   <li>**不下发任何真实设备**。要控制真机，把实例地址改回 http(s) 即可</li>
 * </ul>
 *
 * <p><b>语义必须与真 HA 完全一致</b>（同一套界面要能同时跑演示环境和客户现场）：
 * <ul>
 *   <li>入参与 state attributes 的字段名、单位都照 HA 的 REST 约定：
 *       light 的 {@code brightness} 是 0~255、{@code brightness_pct} 是 0~100、
 *       色温同时有 {@code color_temp_kelvin}（K）和 {@code color_temp}（mired）；
 *       cover 只有 {@code current_position}，没有 {@code position}；
 *       climate 只有 {@code temperature} / {@code current_temperature}，没有 {@code targetTemp}</li>
 *   <li>state 取值照 HA：cover 只有 open/closed（中途位置也是 open）、climate 的 state 就是 hvac_mode</li>
 *   <li>实体不存在时返回成功但什么都不改（HA 对不存在的 entity 也是 200）</li>
 * </ul>
 * 下游 {@code DeviceVisualResolver} 读的就是这些字段 —— 换算错了、字段名造错了，
 * 演示画布上灯不亮、窗帘不动，一眼就能看出来。
 */
@Slf4j
@Component
public class HaVirtualDeviceService {

    /** 虚拟实例的地址前缀。写成取值的形态，方便用户一眼看出这不是真地址 */
    public static final String SCHEME = "virtual://";

    /** HA 的 light.brightness 是 0~255（不是 0~100），brightness_pct 才是 0~100 */
    private static final int BRIGHTNESS_MAX = 255;

    /** 百分比类参数（brightness_pct / position / percentage）统一 0~100 */
    private static final int PCT_MAX = 100;

    /** 空调设定温度范围，与 DeviceServiceImpl.PARAM_RANGES 对齐 */
    private static final double TEMP_MIN = 5.0;
    private static final double TEMP_MAX = 35.0;

    /**
     * 已经 warn 过的「实体不在本租户设备表」的 entityId
     *
     * 演示环境会被反复点，每点一次打一条 warn 会把日志刷满；但完全不记又会让
     * 「点了没反应」无从排查。所以按实体只提醒一次，集合加了上限防止无限增长。
     */
    private final Set<String> warnedMissingEntities = ConcurrentHashMap.newKeySet();

    @Resource
    private DeviceMapper deviceMapper;

    /** 这个地址是不是虚拟实例 */
    public boolean isVirtual(String baseUrl) {
        return baseUrl != null && baseUrl.startsWith(SCHEME);
    }

    /**
     * 执行一条 service 调用（虚拟）
     *
     * <p>找不到设备也返回成功：真实 HA 对不存在的 entity 同样返回 200，
     * 写操作的「下发成功」本来就不代表「设备动了」。这里保持一致，
     * 免得虚拟环境比真实环境更严格，把现场跑得通的场景在验证时判定成失败。
     */
    public HaServiceClient.HaCallResult execute(String domain, String service,
                                                String entityId, JsonNode data, Long instanceId) {
        if (entityId == null || entityId.isBlank()) {
            return HaServiceClient.HaCallResult.fail("entity_id 为空", 400);
        }
        // 不用 selectOne：MyBatis-Plus + PG 在 selectOne 后关闭 statement 会报错，
        // 全项目统一用 selectList + LIMIT 1
        //
        // instanceId 是必须的定位条件：iot_device 的唯一口径是 (instance_id, entity_id)，
        // 同一租户的两个实例可以都含 light.ke_ting_zhu_deng（克隆演示实例很常见），
        // 只按 entityId 取 LIMIT 1 会随机命中另一个实例的行 —— 表现就是「点 A 亮 B」。
        // 传 null 时保持旧行为（只按 entityId 定位），兼容不经过实例解析的旧调用路径。
        List<DeviceDO> found = deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                .eq(instanceId != null, DeviceDO::getInstanceId, instanceId)
                .eq(DeviceDO::getEntityId, entityId)
                .last("LIMIT 1"));
        if (found.isEmpty()) {
            if (warnedMissingEntities.size() > 2_000) {
                warnedMissingEntities.clear();
            }
            if (warnedMissingEntities.add(entityId)) {
                log.warn("[virtual][{} {}] 实体 {} 不在本租户设备表里，按已下发处理（状态未变）",
                        domain, service, entityId);
            }
            return HaServiceClient.HaCallResult.ok();
        }

        DeviceDO device = found.get(0);
        Map<String, Object> attrs = readAttributes(device.getAttributes());
        // 真 HA 的每个实体都带 friendly_name；库里没存过就用设备表的显示名补上，
        // 否则演示环境读出来的 attributes 会比真机少一项
        if (attrs.get("friendly_name") == null && device.getFriendlyName() != null) {
            attrs.put("friendly_name", device.getFriendlyName());
        }

        String newState = applyService(domain, service, data, device.getState(), attrs);

        if (newState != null) {
            device.setState(newState);
        }
        device.setAttributes(JsonUtils.toJsonString(attrs));
        device.setAvailable(true);

        try {
            deviceMapper.updateById(device);
            log.info("[virtual][{} {}] {} → state={} attrs={}", domain, service, entityId,
                    device.getState(), attrs);
        } catch (RuntimeException e) {
            log.warn("[virtual][{} {}] {} 写库失败：{}", domain, service, entityId, e.getMessage());
            return HaServiceClient.HaCallResult.fail("虚拟设备状态写入失败：" + e.getMessage(), 500);
        }
        return HaServiceClient.HaCallResult.ok();
    }

    // ==================== 纯函数核心（不碰库，便于单测） ====================

    /**
     * 按 HA 的语义算出「调用之后」的 state，并把要变动的字段写进 attrs
     *
     * <p>抽成静态纯函数是刻意的：单位换算（255 与 100 的来回）、越界夹取、空参容错
     * 是最容易算错也最值得断言的部分，不该被「必须先有库、有 Spring 上下文」挡住。
     *
     * @param domain       域，如 light / cover
     * @param service      service，如 turn_on / set_cover_position
     * @param data         服务参数，可为 null / 空对象 / 非对象
     * @param currentState 调用前的 state
     * @param attrs        调用前的 attributes，原地修改
     * @return 调用后的 state；null 表示不动（调用方保持原值）
     */
    static String applyService(String domain, String service, JsonNode data,
                               String currentState, Map<String, Object> attrs) {
        String newState = currentState;
        switch (domain == null ? "" : domain) {
            case "light" -> newState = applyLight(safe(service), data, currentState, attrs);
            case "switch", "input_boolean" -> newState = applySwitch(safe(service), currentState);
            case "fan" -> newState = applyFan(safe(service), data, currentState, attrs);
            case "cover" -> newState = applyCover(safe(service), data, currentState, attrs);
            case "climate" -> newState = applyClimate(safe(service), data, currentState, attrs);
            case "scene" -> {
                // HA 的 scene 实体 state 是「最后一次激活的时间戳」，虚拟环境没有这个语义，
                // 返回成功即可，不伪造一个时间（伪造了反而会被当成真实状态展示）
            }
            default -> {
                // media_player / humidifier / vacuum / lock 等：开关语义先够演示用
                newState = switch (safe(service)) {
                    case "turn_on" -> "on";
                    case "turn_off" -> "off";
                    case "toggle" -> isOn(currentState) ? "off" : "on";
                    default -> currentState;
                };
            }
        }
        return newState;
    }

    /** light：turn_on 带亮度/色温要一起生效；关灯保留上次亮度（真 HA 也是这样） */
    private static String applyLight(String service, JsonNode data, String currentState,
                                     Map<String, Object> attrs) {
        switch (service) {
            case "turn_on" -> {
                applyBrightness(data, attrs);
                applyColorTemp(data, attrs);
                applyRgbColor(data, attrs);
                return "on";
            }
            case "turn_off" -> {
                return "off";
            }
            case "toggle" -> {
                return isOn(currentState) ? "off" : "on";
            }
            default -> {
                return currentState;
            }
        }
    }

    /** switch / input_boolean：只有 on/off，没有别的属性 */
    private static String applySwitch(String service, String currentState) {
        return switch (service) {
            case "turn_on" -> "on";
            case "turn_off" -> "off";
            case "toggle" -> isOn(currentState) ? "off" : "on";
            default -> currentState;
        };
    }

    /** fan：state 只有 on/off，转速在 percentage（0~100）里 */
    private static String applyFan(String service, JsonNode data, String currentState,
                                   Map<String, Object> attrs) {
        switch (service) {
            case "turn_on" -> {
                Integer pct = intOf(data, "percentage");
                if (pct == null) {
                    return "on";
                }
                int p = clamp(pct, 0, PCT_MAX);
                attrs.put("percentage", p);
                // 真 HA 里 percentage=0 等价于关机，这里保持一致
                return p <= 0 ? "off" : "on";
            }
            case "turn_off" -> {
                return "off";
            }
            case "toggle" -> {
                return isOn(currentState) ? "off" : "on";
            }
            case "set_percentage" -> {
                Integer pct = intOf(data, "percentage");
                if (pct == null) {
                    return currentState;
                }
                int p = clamp(pct, 0, PCT_MAX);
                attrs.put("percentage", p);
                return p <= 0 ? "off" : "on";
            }
            default -> {
                return currentState;
            }
        }
    }

    /**
     * cover：位置写 {@code current_position}（0~100，真 HA 没有 {@code position} 这个 attribute）
     *
     * state 只有 open / closed：位置 0 = closed，其余（含中途）= open。
     */
    private static String applyCover(String service, JsonNode data, String currentState,
                                     Map<String, Object> attrs) {
        switch (service) {
            case "open_cover", "open" -> {
                attrs.put("current_position", PCT_MAX);
                return "open";
            }
            case "close_cover", "close" -> {
                attrs.put("current_position", 0);
                return "closed";
            }
            case "stop_cover", "stop" -> {
                // 停在中途：位置和 state 都保持原样（真 HA 会按最终位置回到 open/closed，
                // 虚拟环境没有运动过程，没有中间态可回退）
                return currentState;
            }
            case "set_cover_position" -> {
                Integer pos = intOf(data, "position");
                if (pos == null) {
                    return currentState;
                }
                int p = clamp(pos, 0, PCT_MAX);
                attrs.put("current_position", p);
                return coverStateOf(p);
            }
            case "toggle" -> {
                // 真 HA 的 toggle：开着的关掉、关着的全开。优先看位置，没有位置再退回 state
                Integer pos = attrInt(attrs, "current_position");
                boolean open = pos != null
                        ? pos > 0
                        : "open".equalsIgnoreCase(currentState) || "opening".equalsIgnoreCase(currentState);
                int target = open ? 0 : PCT_MAX;
                attrs.put("current_position", target);
                return coverStateOf(target);
            }
            default -> {
                return currentState;
            }
        }
    }

    /**
     * climate：state 就是 hvac_mode（off 时 state=off）
     *
     * 设定温度只改 {@code temperature}（目标温度），{@code current_temperature} 是房间实测值，
     * 保持不动 —— 写成同一个值，演示页上「室温」就会跟着滑杆跳，一眼假。
     */
    private static String applyClimate(String service, JsonNode data, String currentState,
                                       Map<String, Object> attrs) {
        switch (service) {
            case "turn_on" -> {
                // 真 HA 的 turn_on 是「回到上次的模式」，没有可回的模式才用 heat
                String mode = attrStr(attrs, "hvac_mode");
                if (mode == null || "off".equalsIgnoreCase(mode)) {
                    mode = "heat";
                }
                attrs.put("hvac_mode", mode);
                return mode;
            }
            case "turn_off" -> {
                attrs.put("hvac_mode", "off");
                return "off";
            }
            case "set_temperature" -> {
                Double temp = doubleOf(data, "temperature");
                if (temp != null) {
                    // 保留一位小数：HA 的 temperature 是 float（26.0 / 26.5）
                    attrs.put("temperature", Math.round(clampTemp(temp) * 10) / 10.0);
                }
                return currentState;
            }
            case "set_hvac_mode" -> {
                String mode = str(data, "hvac_mode");
                if (mode == null || mode.isBlank()) {
                    return currentState;
                }
                // 归一化后再写：attr 与 state 必须是同一个值（" Heat " 会让下游按 state 匹配不上模式）
                String m = mode.trim().toLowerCase();
                attrs.put("hvac_mode", m);
                return m;
            }
            case "set_fan_mode" -> {
                String mode = str(data, "fan_mode");
                if (mode != null && !mode.isBlank()) {
                    attrs.put("fan_mode", mode);
                }
                // 改风速不影响开关状态
                return currentState;
            }
            default -> {
                return currentState;
            }
        }
    }

    // ==================== 字段换算 ====================

    /**
     * 亮度：两种入参都收，两个属性都写
     *
     * <p>真 HA 的 light.turn_on 同时接受 brightness(0~255) 与 brightness_pct(0~100)，
     * 同时给时以 pct 为准（它是在 brightness 之后换算覆盖的）。
     * 写回的 attributes 里 brightness 必须是 0~255 —— 写成 0~100 下游会当成「20% 亮度」。
     * 两个都给出来，是为了让「只读 brightness」和「只读 pct」的下游都能拿到值。
     */
    private static void applyBrightness(JsonNode data, Map<String, Object> attrs) {
        Integer pct = intOf(data, "brightness_pct");
        if (pct != null) {
            int p = clamp(pct, 0, PCT_MAX);
            attrs.put("brightness_pct", p);
            attrs.put("brightness", brightnessOfPct(p));
            return;
        }
        Integer brightness = intOf(data, "brightness");
        if (brightness != null) {
            int b = clamp(brightness, 0, BRIGHTNESS_MAX);
            attrs.put("brightness", b);
            attrs.put("brightness_pct", pctOfBrightness(b));
        }
    }

    /** 0~100 → 0~255（HA 的换算公式：round(pct * 255 / 100)） */
    static int brightnessOfPct(int pct) {
        return (int) Math.round(clamp(pct, 0, PCT_MAX) * BRIGHTNESS_MAX / 100.0);
    }

    /** 0~255 → 0~100（round(brightness * 100 / 255)），255 要得到 100 而不是 99 */
    static int pctOfBrightness(int brightness) {
        return (int) Math.round(clamp(brightness, 0, BRIGHTNESS_MAX) * PCT_MAX / 255.0);
    }

    /**
     * 色温：真 HA 的 attributes 里 kelvin 与 mired 两个都在
     *
     * 入参只给 mired（老固件/老前端）时反算 kelvin，保证两个字段始终成对出现。
     */
    private static void applyColorTemp(JsonNode data, Map<String, Object> attrs) {
        Integer kelvin = intOf(data, "color_temp_kelvin");
        if (kelvin == null) {
            Integer mired = intOf(data, "color_temp");
            if (mired != null && mired > 0) {
                kelvin = (int) Math.round(1_000_000.0 / mired);
            }
        }
        if (kelvin == null || kelvin <= 0) {
            return;
        }
        attrs.put("color_temp_kelvin", kelvin);
        attrs.put("color_temp", (int) Math.round(1_000_000.0 / kelvin));
    }

    /** rgb_color 是三元组 [r,g,b]，越界夹到 0~255（下游按数组解析颜色） */
    private static void applyRgbColor(JsonNode data, Map<String, Object> attrs) {
        JsonNode rgb = field(data, "rgb_color");
        if (rgb == null || !rgb.isArray() || rgb.size() < 3) {
            return;
        }
        List<Integer> values = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) {
            values.add(clamp(rgb.get(i).asInt(), 0, BRIGHTNESS_MAX));
        }
        attrs.put("rgb_color", values);
    }

    private static String coverStateOf(int position) {
        return position <= 0 ? "closed" : "open";
    }

    // ==================== 工具 ====================

    /**
     * 读已有 attributes，坏的当空对象 —— 不能让一条脏数据把整个控制打挂
     *
     * <p>刻意解析成 Map 而不是把每个值都 asString()：真 HA 存的是原生 JSON，
     * brightness / temperature 都是数字。若在虚拟通道里全转成字符串，
     * 下游 {@code DeviceVisualResolver#intOf} 只认 {@code isNumber()}，
     * 就会静默丢掉亮度 —— 表现就是「真机有值，虚拟环境没有」。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> readAttributes(String json) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return map;
        }
        try {
            Map<String, Object> parsed = JsonUtils.parseObject(json, Map.class);
            if (parsed != null) {
                map.putAll(parsed);
            }
        } catch (RuntimeException e) {
            log.debug("[virtual] attributes 解析失败，按空处理：{}", e.getMessage());
        }
        return map;
    }

    private static JsonNode field(JsonNode data, String key) {
        if (data == null || !data.isObject()) {
            return null;
        }
        JsonNode v = data.get(key);
        return v == null || v.isNull() ? null : v;
    }

    private static Integer intOf(JsonNode data, String key) {
        Double v = doubleOf(data, key);
        // 走 double 再取整：前端偶尔把 "80" 传成 80.0，直接 Integer.parseInt 会解析失败
        return v == null ? null : (int) Math.round(v);
    }

    private static Double doubleOf(JsonNode data, String key) {
        JsonNode v = field(data, key);
        if (v == null) {
            return null;
        }
        if (v.isNumber()) {
            return v.asDouble();
        }
        try {
            return Double.parseDouble(v.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String str(JsonNode data, String key) {
        JsonNode v = field(data, key);
        return v == null ? null : v.asString();
    }

    /** 从 attributes 里取整型（库里可能存成数字，也可能被历史数据存成字符串） */
    private static Integer attrInt(Map<String, Object> attrs, String key) {
        Object v = attrs.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return (int) Math.round(n.doubleValue());
        }
        try {
            return (int) Math.round(Double.parseDouble(String.valueOf(v).trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String attrStr(Map<String, Object> attrs, String key) {
        Object v = attrs.get(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v);
        return s.isBlank() ? null : s;
    }

    private static boolean isOn(String state) {
        return "on".equalsIgnoreCase(state);
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clampTemp(double v) {
        return Math.max(TEMP_MIN, Math.min(TEMP_MAX, v));
    }
}
