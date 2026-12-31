/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 设备可视化中间模型（渲染层唯一依赖）
 *
 * <b>为什么要有这一层</b>
 *   2D 画布用 SVG + DOM 画，将来 3D 用 three.js 画。两者消费的必须是同一份数据，
 *   否则换渲染器就要重写一遍状态解析 —— 那等于推倒重来。
 *   所以后端把 HA 的原始 state（on / open / heat / 数值…）和 attributes（jsonb）
 *   统一算成这个与渲染无关的模型，前端只管按它画画，不理解 HA 的状态语义。
 *
 * <b>字段都做了归一化</b>
 *   - 百分比一律 0~100 整数（HA 的 brightness 是 0~255，前端不该知道这件事）
 *   - 颜色一律 #rrggbb 字符串（HA 给的是 [r,g,b] 数组）
 *   - 色温一律开尔文整数（HA 新固件用 color_temp_kelvin，老固件用 mireds，这里都转成 K）
 *   - 开关一律布尔（light/switch/fan 是 on/off，cover 是 open/closed，climate 是 off 与其它）
 */
@Schema(description = "设备可视化中间模型，2D/3D 渲染层共用")
@Data
public class DeviceVisualVO {

    @Schema(description = "设备编号")
    private Long deviceId;

    /**
     * 状态来源：ha = 真实设备回读；local = 未绑实体时的本地状态（虚拟设备）
     *
     * 前端据此决定控制走哪条链路，并在卡片上标注「本地」，避免让人误以为在真机上下发。
     */
    private String source;

    @Schema(description = "设备域：light / switch / fan / cover / climate / sensor / media_player / lock / 其它",
            example = "light")
    private String domain;

    @Schema(description = "是否在线可用；false 时前端画灰态，不播放任何动效")
    private Boolean available;

    @Schema(description = "不可用原因（available=false 时有值），如「HA 返回 unavailable」")
    private String unavailableReason;

    // ========== 开关类（light / switch / fan / cover / climate 共用） ==========

    @Schema(description = "归一化后的开关状态：灯/开关/风扇 on，窗帘 open，空调非 off")
    private Boolean on;

    // ========== 灯 ==========

    @Schema(description = "亮度百分比 0~100（HA 的 brightness 0~255 已换算）；null 表示该灯不支持调光")
    private Integer brightnessPct;

    @Schema(description = "色温（开尔文）；null 表示不支持调色温或当前为 RGB 模式")
    private Integer colorTempK;

    @Schema(description = "颜色 #rrggbb；null 表示不支持 RGB 或当前为色温模式")
    private String rgbHex;

    // ========== 窗帘 ==========

    @Schema(description = "开合百分比 0~100（0 全关 / 100 全开）；null 表示不支持位置反馈")
    private Integer positionPct;

    // ========== 空调 / 风扇 ==========

    @Schema(description = "风速档位原文，如 low / medium / high / auto（HA 原样返回，前端按档位取动画速度）")
    private String fanSpeed;

    @Schema(description = "空调模式：off / heat / cool / dry / fan_only / auto")
    private String hvacMode;

    @Schema(description = "设定温度")
    private BigDecimal targetTemp;

    @Schema(description = "当前温度（有传感器时才有）")
    private BigDecimal currentTemp;

    // ========== 传感器 ==========

    @Schema(description = "数值型状态的原始值（传感器/U 值等），非数值状态为空")
    private BigDecimal numericValue;

    @Schema(description = "单位（°C / % / lux…）")
    private String unit;

    // ========== 展示 ==========

    @Schema(description = "给人看的状态文案，如「开 · 60%」「制热 24°C」「开 · 30%」")
    private String stateText;

    @Schema(description = "HA 原始状态值，仅用于排查（前端不要用它做逻辑判断）")
    private String rawState;

}
