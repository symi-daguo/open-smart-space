/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 设备可视化：可复用的纯函数（2D 渲染器与将来的 3D 渲染器共用）
 *
 * 这里只做「数值 → 视觉参数」的换算，不碰 DOM、不碰 three.js。
 * 两边都 import 同一份，才能保证 2D 与 3D 的灯色、光晕强度看起来是一致的。
 */
import type { DeviceVisual } from '@/api/saas/plan/designer'

/**
 * 色温（开尔文）→ #rrggbb
 *
 * 用黑体辐射的经典近似（Tanner Helland 的拟合），误差在肉眼可接受范围内，
 * 比「暖黄/冷白两档硬编码」真实得多 —— 灯带调到 3000K 和 4000K 应该看得出差别。
 *
 * 不引第三方色温库：一个公式三十行，引包反而多一份体积与升级负担。
 */
export const colorTempToRgb = (kelvin?: number | null): string => {
  if (!kelvin || kelvin <= 0) {
    return '#ffd9a0'
  }
  // 超出常见范围直接夹住：HA 正常给 2000~6500，个别灯珠会报 1500 或 9000
  const k = Math.min(10000, Math.max(1000, kelvin)) / 100
  let r: number
  let g: number
  let b: number

  if (k <= 66) {
    r = 255
    g = 99.4708025861 * Math.log(k) - 161.1195681661
  } else {
    r = 329.698727446 * Math.pow(k - 60, -0.1332047592)
    g = 288.1221695283 * Math.pow(k - 60, -0.0755148492)
  }

  if (k >= 66) {
    b = 255
  } else if (k <= 19) {
    b = 0
  } else {
    b = 138.5177312231 * Math.log(k - 10) - 305.0447927307
  }

  const clamp = (v: number) => Math.max(0, Math.min(255, Math.round(v)))
  return '#' + [clamp(r), clamp(g), clamp(b)].map((v) => v.toString(16).padStart(2, '0')).join('')
}

/** 灯的发光色：RGB 优先，其次色温，都没有时给暖白 */
export const lightGlowColor = (visual?: DeviceVisual): string => {
  if (!visual) {
    return '#ffd9a0'
  }
  if (visual.rgbHex) {
    return visual.rgbHex
  }
  return colorTempToRgb(visual.colorTempK)
}

/**
 * 灯的发光强度 0~1
 *
 * 亮度百分比直接映射会有个问题：10% 的灯几乎看不见，视觉上等于"没开"，
 * 用户会以为没生效。所以做一次压缩（开方），把低亮度抬起来。
 */
export const lightIntensity = (visual?: DeviceVisual): number => {
  if (!visual || !visual.on || visual.available === false) {
    return 0
  }
  const pct = visual.brightnessPct
  if (pct === undefined || pct === null) {
    // 不支持调光的灯：开了就是满亮
    return 1
  }
  return Math.max(0.12, Math.sqrt(Math.max(0, Math.min(100, pct)) / 100))
}

/** 窗帘遮住的比例 0~1（0 = 全开看得见，1 = 全关挡住） */
export const coverOpacity = (visual?: DeviceVisual): number => {
  if (!visual) {
    return 0
  }
  const pct = visual.positionPct
  if (pct === undefined || pct === null) {
    return visual.on ? 1 : 0
  }
  // 位置 100 = 全开（帘子收起来），位置 0 = 全关（挡住）
  return Math.max(0, Math.min(1, (100 - pct) / 100))
}

/**
 * 空调气流的视觉节奏
 *
 * 返回 null 表示不吹风（关机 / 不可用）。
 * durationSec 越小越快；lines 是气流线条数。
 */
export const climateAirflow = (
  visual?: DeviceVisual
): { lines: number; durationSec: number; color: string } | null => {
  if (!visual || !visual.on || visual.available === false) {
    return null
  }
  // 必须先判 domain：只判 on 的话，所有「开着」的设备（灯、开关、窗帘）
  // 都会算出一组默认气流线 —— 实测灯上真的冒出了 4 条风，很荒唐。
  const domain = visual.domain || ''
  if (domain !== 'climate' && domain !== 'fan') {
    return null
  }
  const speed = (visual.fanSpeed || '').toLowerCase()
  // 风速可能来自英文档位，也可能是中文/自定义 preset，所以按关键词匹配而不是精确相等
  let lines = 4
  let durationSec = 2.2
  if (speed.includes('high') || speed.includes('高')) {
    lines = 6
    durationSec = 1.2
  } else if (speed.includes('med') || speed.includes('中')) {
    lines = 5
    durationSec = 1.7
  } else if (speed.includes('low') || speed.includes('低')) {
    lines = 3
    durationSec = 2.6
  } else if (speed.includes('auto') || speed.includes('自动')) {
    lines = 4
    durationSec = 2.0
  }

  const mode = (visual.hvacMode || '').toLowerCase()
  const color = mode.includes('heat') ? '#f59e0b' : mode.includes('cool') ? '#0ea5e9' : '#94a3b8'
  return { lines, durationSec, color }
}

/** 设备是否处于「明显有动静」的状态，用来决定要不要跑动画（性能红线：不动的就别动画） */
export const isAnimating = (visual?: DeviceVisual): boolean => {
  if (!visual || visual.available === false) {
    return false
  }
  const domain = visual.domain || ''
  if (domain === 'climate' || domain === 'fan') {
    return Boolean(visual.on)
  }
  if (domain === 'cover') {
    return visual.rawState === 'opening' || visual.rawState === 'closing'
  }
  return false
}
