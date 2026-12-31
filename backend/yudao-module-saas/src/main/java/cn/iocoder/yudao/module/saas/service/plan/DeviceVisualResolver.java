/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.DeviceVisualVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 设备状态 → 可视化中间模型
 *
 * <b>纯静态工具，不碰数据库、不抛业务异常</b>：调用方是设计器查询，一个设备属性解析失败
 * 不该让整张图打不开。解析不了就给 available=false + 原因，前端画灰态。
 *
 * <b>归一化规则集中在这里</b>，前端与将来的 3D 渲染器都不需要理解 HA 的状态语义：
 *   light        on/off            + brightness / color_temp_kelvin / rgb_color
 *   switch/fan   on/off            + percentage（fan）
 *   cover        open/closed/opening/closing + current_position
 *   climate      非 off 即视为开    + temperature / current_temperature / fan_mode
 *   sensor       数值 + 单位
 *
 * 百分比统一 0~100：HA 的 brightness 是 0~255，这件事不该扩散到前端。
 */
@Slf4j
public final class DeviceVisualResolver {

    /** HA 里表示「读不到状态」的几种值，一律按不可用处理 */
    private static final Set<String> UNAVAILABLE_STATES = Set.of("unavailable", "unknown", "None", "none", "");

    private DeviceVisualResolver() {
    }

    public static DeviceVisualVO resolve(DeviceDO device) {
        DeviceVisualVO vo = new DeviceVisualVO();
        vo.setDeviceId(device.getId());
        vo.setDomain(device.getDomain());
        vo.setSource("ha");
        vo.setRawState(device.getState());

        String state = device.getState() == null ? "" : device.getState().trim();
        boolean unavailable = Boolean.FALSE.equals(device.getAvailable())
                || UNAVAILABLE_STATES.contains(state);
        if (unavailable) {
            vo.setAvailable(false);
            vo.setUnavailableReason(state.isEmpty() ? "还没有状态" : "HA 返回 " + state);
            vo.setOn(false);
            vo.setStateText("不可用");
            // 不可用时仍把已缓存的属性带上：前端可以画「记得上次亮度」的灰态，
            // 比直接一片空白更容易让人看出这台设备是失联而不是没有
            applyAttributes(device, vo);
            return vo;
        }

        vo.setAvailable(true);
        applyAttributes(device, vo);
        applyState(device, vo, state);
        return vo;
    }

    // ==================== 本地（虚拟）设备 ====================

    /**
     * 点位类型的默认能力模板
     *
     * 没绑实体时，点位也要有「能点什么」。这张表就是给它一套合理的初始状态：
     * 灯默认开着 90% 亮度、窗帘默认关着、空调默认 26℃ 制冷。
     * 初始状态不给「空」—— 空状态下前端不知道能画哪些控件，整个卡片就是死的。
     */
    /**
     * 推断 domain
     *
     * 优先用点位类型；类型为空时按产品名兜底 —— 早期点位很多 point_type 是 null
     * （建表时还没有这个字段），如果不兜底，一盏灯会被当成「开关」，
     * 卡片上就没有亮度滑杆，用户会觉得功能缺了。
     */
    private static String domainOf(Integer pointType, String productName) {
        if (pointType != null) {
            return domainOfPointType(pointType);
        }
        String n = productName == null ? "" : productName;
        if (n.contains("灯") || n.contains("光")) {
            return "light";
        }
        if (n.contains("帘") || n.contains("窗")) {
            return "cover";
        }
        if (n.contains("空调") || n.contains("新风机") || n.contains("地暖") || n.contains("暖")) {
            return "climate";
        }
        if (n.contains("传感") || n.contains("探测") || n.contains("报警") || n.contains("门磁")) {
            return "sensor";
        }
        return "switch";
    }

    private static String domainOfPointType(Integer pointType) {
        if (pointType == null) {
            return "switch";
        }
        return switch (pointType) {
            case 1 -> "light";
            case 3, 7, 8 -> "switch";
            case 4 -> "sensor";
            case 5 -> "cover";
            case 6 -> "climate";
            default -> "switch";
        };
    }

    /**
     * 本地状态 → 可视化模型（未绑 HA 实体时用）
     *
     * 用 Map 而不是 JsonNode：Jackson 3 把 JsonNode 的一批方法改了名
     * （fields→properties、TextNode→StringNode），这里只要读几个标量，
     * 用 Map 最省事也最不容易被版本升级打断。
     *
     * @param pointType       点位类型（1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他）
     * @param localStateJson  库里存的 local_state（可能为 null，表示还没动过）
     */
    /**
     * 本地状态 → 可视化模型（未绑 HA 实体时用）
     *
     * <p>不带设备域的旧签名，保留给还没改造的调用方；新代码请用带 deviceDomain 的重载，
     * 否则「产品类目配了域」这件事会被忽略掉。
     */
    public static DeviceVisualVO resolveLocal(Integer pointType, String localStateJson, String productName) {
        return resolveLocal(pointType, localStateJson, productName, null);
    }

    /**
     * 本地状态 → 可视化模型（带设备域）
     *
     * @param deviceDomain 已解析好的设备域（产品类目优先）；为空时退回点位类型 / 产品名
     */
    @SuppressWarnings("unchecked")
    public static DeviceVisualVO resolveLocal(Integer pointType, String localStateJson, String productName,
                                              String deviceDomain) {
        String domain = deviceDomain == null || deviceDomain.isBlank()
                ? domainOf(pointType, productName)
                : deviceDomain.trim().toLowerCase();
        DeviceVisualVO vo = new DeviceVisualVO();
        vo.setSource("local");
        vo.setDomain(domain);
        vo.setAvailable(true);

        Map<String, Object> state = new LinkedHashMap<>();
        if (localStateJson != null && !localStateJson.isBlank()) {
            try {
                Map<String, Object> parsed = JsonUtils.parseObject(localStateJson, Map.class);
                if (parsed != null) {
                    state = parsed;
                }
            } catch (Exception e) {
                // 状态坏了不能把整张图弄挂：退回默认值，前端照常能点
                log.warn("[resolveLocal] local_state 解析失败，按默认值处理: {}", localStateJson);
            }
        }

        switch (domain) {
            case "light" -> {
                boolean on = boolOf(state, "on", true);
                vo.setOn(on);
                vo.setBrightnessPct(intOf(state, "brightness_pct", 90));
                vo.setColorTempK(intOf(state, "color_temp_k", 4000));
                vo.setStateText(on ? "开 · " + vo.getBrightnessPct() + "%" : "关");
            }
            case "cover" -> {
                int pos = intOf(state, "position_pct", 0);
                vo.setPositionPct(pos);
                vo.setOn(pos > 0);
                vo.setRawState(pos > 0 ? "open" : "closed");
                vo.setStateText(pos <= 0 ? "关" : (pos >= 100 ? "全开" : "开 " + pos + "%"));
            }
            case "climate" -> {
                boolean on = boolOf(state, "on", true);
                vo.setOn(on);
                vo.setHvacMode(strOf(state, "hvac_mode", "cool"));
                vo.setTargetTemp(decimalOf(state, "target_temp", "26"));
                vo.setFanSpeed(strOf(state, "fan_mode", null));
                vo.setStateText(on ? modeText(vo.getHvacMode()) + " · " + stripZero(vo.getTargetTemp()) + "℃" : "关");
            }
            case "sensor" -> {
                // 传感器只读：没有数值就是没有，不编
                vo.setOn(false);
                vo.setStateText("未接实体");
            }
            default -> {
                boolean on = boolOf(state, "on", false);
                vo.setOn(on);
                vo.setStateText(on ? "开" : "关");
            }
        }
        return vo;
    }

    private static String modeText(String mode) {
        if (mode == null) {
            return "制冷";
        }
        return switch (mode) {
            case "heat" -> "制热";
            case "auto" -> "自动";
            case "dry" -> "除湿";
            case "fan_only" -> "送风";
            case "off" -> "关";
            default -> "制冷";
        };
    }

    private static String stripZero(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }

    private static boolean boolOf(Map<String, Object> m, String field, boolean def) {
        Object v = m.get(field);
        if (v == null) {
            return def;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        return "true".equalsIgnoreCase(String.valueOf(v));
    }

    private static int intOf(Map<String, Object> m, String field, int def) {
        Object v = m.get(field);
        if (v == null) {
            return def;
        }
        try {
            return (int) Math.round(Double.parseDouble(String.valueOf(v)));
        } catch (Exception e) {
            return def;
        }
    }

    private static String strOf(Map<String, Object> m, String field, String def) {
        Object v = m.get(field);
        if (v == null) {
            return def;
        }
        String s = String.valueOf(v);
        return s.isBlank() ? def : s;
    }

    private static BigDecimal decimalOf(Map<String, Object> m, String field, String def) {
        Object v = m.get(field);
        if (v == null) {
            return new BigDecimal(def);
        }
        try {
            return new BigDecimal(String.valueOf(v));
        } catch (Exception e) {
            return new BigDecimal(def);
        }
    }

    // ==================== attributes ====================

    private static void applyAttributes(DeviceDO device, DeviceVisualVO vo) {
        JsonNode attrs = parseAttributes(device);
        if (attrs == null) {
            return;
        }
        String domain = device.getDomain() == null ? "" : device.getDomain();

        switch (domain) {
            case "light" -> {
                Integer brightness = intOf(attrs, "brightness");
                Integer brightnessPct = intOf(attrs, "brightness_pct");
                if (brightnessPct != null) {
                    vo.setBrightnessPct(clampPct(brightnessPct));
                } else if (brightness != null && brightness >= 0) {
                    // HA 的 brightness 是 0~255，四舍五入到百分比；255 应该是 100 而不是 99
                    vo.setBrightnessPct(clampPct((int) Math.round(brightness * 100.0 / 255.0)));
                }
                Integer kelvin = intOf(attrs, "color_temp_kelvin");
                if (kelvin == null) {
                    Integer mireds = intOf(attrs, "color_temp");
                    // 老固件只给 mireds：K = 1_000_000 / mireds
                    if (mireds != null && mireds > 0) {
                        kelvin = Math.round(1_000_000f / mireds);
                    }
                }
                vo.setColorTempK(kelvin);
                vo.setRgbHex(hexOf(attrs.get("rgb_color")));
            }
            case "cover" -> {
                Integer position = intOf(attrs, "current_position");
                if (position != null) {
                    vo.setPositionPct(clampPct(position));
                } else if (attrs.has("current_tilt_position")) {
                    // 只有倾斜角度的百叶：用它近似开合度，总比没有好
                    vo.setPositionPct(clampPct(intOf(attrs, "current_tilt_position")));
                }
            }
            case "climate" -> {
                vo.setTargetTemp(decimalOf(attrs, "temperature"));
                vo.setCurrentTemp(decimalOf(attrs, "current_temperature"));
                vo.setFanSpeed(textOf(attrs, "fan_mode"));
                if (vo.getHvacMode() == null) {
                    vo.setHvacMode(textOf(attrs, "hvac_action"));
                }
            }
            case "fan" -> {
                Integer percentage = intOf(attrs, "percentage");
                if (percentage != null) {
                    vo.setBrightnessPct(clampPct(percentage));
                }
                String preset = textOf(attrs, "preset_mode");
                if (preset != null) {
                    vo.setFanSpeed(preset);
                }
            }
            case "media_player" -> {
                Integer volume = intOf(attrs, "volume_level");
                if (volume != null) {
                    vo.setBrightnessPct(clampPct(volume));
                }
            }
            default -> {
                // sensor / binary_sensor / lock 等：下面按 state 处理
            }
        }

        String unit = textOf(attrs, "unit_of_measurement");
        if (unit != null) {
            vo.setUnit(unit);
        }
        if (vo.getFanSpeed() == null && "climate".equals(domain)) {
            vo.setFanSpeed(textOf(attrs, "fan_mode"));
        }
    }

    // ==================== state ====================

    private static void applyState(DeviceDO device, DeviceVisualVO vo, String state) {
        String domain = device.getDomain() == null ? "" : device.getDomain();
        String lower = state.toLowerCase();

        switch (domain) {
            case "light", "switch", "fan", "input_boolean", "automation" -> {
                boolean on = "on".equals(lower) || "true".equals(lower);
                vo.setOn(on);
                vo.setStateText(on ? onText(vo, "开") : "关");
            }
            case "cover" -> {
                // 窗帘的「开」是 open，另外两个是运行中；tilt 型只有 opened/closed
                boolean open = lower.startsWith("open") || "opening".equals(lower);
                vo.setOn(open);
                if (vo.getPositionPct() != null) {
                    vo.setStateText((open ? "开" : "关") + " · " + vo.getPositionPct() + "%");
                } else {
                    vo.setStateText(switch (lower) {
                        case "opening" -> "正在打开";
                        case "closing" -> "正在关闭";
                        case "open" -> "已打开";
                        case "closed" -> "已关闭";
                        default -> state;
                    });
                }
            }
            case "climate" -> {
                boolean on = !"off".equals(lower);
                vo.setOn(on);
                vo.setHvacMode(on ? lower : "off");
                String modeText = switch (lower) {
                    case "heat" -> "制热";
                    case "cool" -> "制冷";
                    case "dry" -> "除湿";
                    case "fan_only" -> "送风";
                    case "auto", "heat_cool" -> "自动";
                    case "off" -> "关";
                    default -> state;
                };
                if (on && vo.getTargetTemp() != null) {
                    vo.setStateText(modeText + " " + trimNumber(vo.getTargetTemp()) + "°C");
                } else {
                    vo.setStateText(modeText);
                }
            }
            case "lock" -> {
                boolean locked = "locked".equals(lower);
                vo.setOn(!locked);
                vo.setStateText(locked ? "已上锁" : "已解锁");
            }
            case "media_player" -> {
                boolean playing = "playing".equals(lower);
                vo.setOn(playing);
                vo.setStateText(switch (lower) {
                    case "playing" -> "播放中";
                    case "paused" -> "已暂停";
                    case "idle" -> "待机";
                    case "off" -> "关";
                    default -> state;
                });
            }
            case "binary_sensor" -> {
                boolean on = "on".equals(lower);
                vo.setOn(on);
                vo.setStateText(on ? "触发" : "正常");
            }
            default -> {
                // 数值型：能给数值就给，前端按需展示
                BigDecimal numeric = toDecimal(state);
                if (numeric != null) {
                    vo.setNumericValue(numeric);
                    vo.setStateText(vo.getUnit() == null
                            ? trimNumber(numeric)
                            : trimNumber(numeric) + vo.getUnit());
                } else {
                    vo.setOn(null);
                    vo.setStateText(state);
                }
            }
        }
    }

    // ==================== 小工具 ====================

    /** 展示文案里带上亮度，让「开了但很暗」和「全亮」在视觉上能对应起来 */
    private static String onText(DeviceVisualVO vo, String prefix) {
        if (vo.getBrightnessPct() != null) {
            return prefix + " · " + vo.getBrightnessPct() + "%";
        }
        return prefix;
    }

    private static JsonNode parseAttributes(DeviceDO device) {
        String raw = device.getAttributes();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            JsonNode node = JsonUtils.parseTree(raw);
            return node == null || node.isNull() ? null : node;
        } catch (Exception e) {
            // 属性坏了不影响画布：上层按「没有属性」处理
            log.debug("[parseAttributes][设备({}) 属性不是合法 JSON，忽略]", device.getId(), e);
            return null;
        }
    }

    private static Integer intOf(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        return value.asInt();
    }

    private static BigDecimal decimalOf(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        return value.decimalValue();
    }

    private static String textOf(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString()) {
            return null;
        }
        String text = value.asString();
        return text == null || text.isBlank() ? null : text;
    }

    /** HA 的 rgb_color 是 [r,g,b] 三元组 */
    private static String hexOf(JsonNode node) {
        if (node == null || !node.isArray() || node.size() < 3) {
            return null;
        }
        int r = node.get(0).asInt();
        int g = node.get(1).asInt();
        int b = node.get(2).asInt();
        return String.format("#%02x%02x%02x", clamp255(r), clamp255(g), clamp255(b));
    }

    private static int clamp255(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private static int clampPct(Integer value) {
        if (value == null) {
            return 0;
        }
        return Math.max(0, Math.min(100, value));
    }

    private static BigDecimal toDecimal(String text) {
        try {
            return new BigDecimal(text.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static String trimNumber(BigDecimal value) {
        return value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
