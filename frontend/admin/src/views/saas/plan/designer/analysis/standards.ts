/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 照度标准表 / 房间匹配 / WiFi 模型常量
 *
 * 照度参考值参考 GB 50034-2013 住宅/办公建筑照明标准值与 LPD 限值，仅作设计参考；
 * WiFi 模型采用 ITU-R P.1238-12 室内对数距离路径损耗模型。
 *
 * 这里只放静态标准与常量，不放计算逻辑。
 */

import type { AnalysisRoom } from './types'

/** 照度标准条目 */
export interface IlluminanceStandard {
  /** 标准 key（与 roomType 取值一致） */
  key: string
  /** 标准名称 */
  name: string
  /** 参考照度 lx */
  lx: number
  /** 参考均匀度 U0（最小/平均） */
  u0: number
  /** LPD 限值 W/㎡ */
  lpdLimit: number
  /** 房间名关键词（命中即归类） */
  keywords: string[]
  /** 标准依据说明 */
  basis: string
}

export const STANDARD_BASIS =
  '参考 GB 50034-2013 住宅/办公建筑照明标准值与 LPD 限值，设计参考'

/**
 * 照度标准表。
 * 注意：keyword 匹配顺序在 MATCH_ORDER 中显式控制（书房优先于卧室等），
 * 表内排列顺序不代表匹配优先级。
 */
const RAW_STANDARDS: Omit<IlluminanceStandard, 'basis'>[] = [
  { key: 'living', name: '起居室（一般活动）', lx: 100, u0: 0.4, lpdLimit: 6.5, keywords: ['客厅', '起居'] },
  { key: 'dining', name: '餐厅', lx: 150, u0: 0.4, lpdLimit: 6.5, keywords: ['餐厅'] },
  { key: 'kitchen', name: '厨房（操作台）', lx: 150, u0: 0.6, lpdLimit: 6.5, keywords: ['厨房'] },
  { key: 'bedroom', name: '卧室（一般活动）', lx: 75, u0: 0.4, lpdLimit: 6.5, keywords: ['卧室', '主卧', '次卧', '老人房', '儿童房'] },
  { key: 'bathroom', name: '卫生间', lx: 100, u0: 0.4, lpdLimit: 6.5, keywords: ['卫生间', '卫浴', '洗手间', '浴室'] },
  { key: 'study', name: '书房（书写阅读）', lx: 300, u0: 0.6, lpdLimit: 6.5, keywords: ['书房'] },
  { key: 'closet', name: '衣帽间', lx: 100, u0: 0.4, lpdLimit: 6.5, keywords: ['衣帽'] },
  { key: 'balcony', name: '阳台/露台', lx: 50, u0: 0.4, lpdLimit: 6.5, keywords: ['阳台', '露台'] },
  { key: 'corridor', name: '走道/楼梯/玄关', lx: 50, u0: 0.4, lpdLimit: 6.5, keywords: ['走道', '走廊', '楼梯', '玄关', '过道', '前室'] },
  { key: 'office', name: '办公室', lx: 300, u0: 0.6, lpdLimit: 9.0, keywords: ['办公室', '办公'] },
  { key: 'meeting', name: '会议室', lx: 300, u0: 0.6, lpdLimit: 9.0, keywords: ['会议室', '会议'] },
  { key: 'reception', name: '接待室/前台', lx: 300, u0: 0.6, lpdLimit: 9.0, keywords: ['接待', '前台', '大堂'] },
  { key: 'other', name: '其他/未分类', lx: 100, u0: 0.4, lpdLimit: 6.5, keywords: [] }
]

export const ILLUMINANCE_STANDARDS: IlluminanceStandard[] = RAW_STANDARDS.map((s) => ({
  ...s,
  basis: STANDARD_BASIS
}))

/**
 * 关键词匹配优先级（从前到后）。
 * 书房在卧室之前；卫/厨等关键词互不冲突；接待/办公/会议先于通用词。
 */
const MATCH_ORDER = [
  'study',
  'kitchen',
  'bathroom',
  'office',
  'meeting',
  'reception',
  'dining',
  'living',
  'bedroom',
  'closet',
  'balcony',
  'corridor',
  'other'
]

const STANDARD_MAP = new Map(ILLUMINANCE_STANDARDS.map((s) => [s.key, s]))

/** 按 key 取标准；未知 key 回退 other。 */
export function getStandard(key?: string | null): IlluminanceStandard {
  if (key && STANDARD_MAP.has(key)) return STANDARD_MAP.get(key) as IlluminanceStandard
  return STANDARD_MAP.get('other') as IlluminanceStandard
}

/**
 * 房间 → 照度标准匹配。
 * 1. roomType 命中表 key 优先；
 * 2. 否则按房间名关键词按 MATCH_ORDER 顺序匹配；
 * 3. 未命中 → other。
 */
export function matchStandard(roomName?: string | null, roomType?: string | null): IlluminanceStandard {
  if (roomType && STANDARD_MAP.has(roomType)) {
    return STANDARD_MAP.get(roomType) as IlluminanceStandard
  }
  const name = (roomName || '').trim()
  if (name) {
    for (const key of MATCH_ORDER) {
      const std = STANDARD_MAP.get(key) as IlluminanceStandard
      if (std.keywords.some((kw) => name.includes(kw))) return std
    }
  }
  return STANDARD_MAP.get('other') as IlluminanceStandard
}

/** 供房间类型下拉等 UI 使用：key + 名称 + 参考 lx。 */
export const ALL_STANDARD_OPTIONS = ILLUMINANCE_STANDARDS.map((s) => ({
  key: s.key,
  name: s.name,
  lx: s.lx,
  u0: s.u0,
  lpdLimit: s.lpdLimit
}))

/** 便捷入口：直接从房间对象匹配。 */
export function standardOfRoom(room: AnalysisRoom): IlluminanceStandard {
  return matchStandard(room.name, room.roomType)
}

// ==================== WiFi（ITU-R P.1238-12）常量 ====================

export type WifiBand = '2.4' | '5'

/** 频段载波频率 MHz（P.1238 模型输入） */
export const WIFI_FREQUENCY_MHZ: Record<WifiBand, number> = {
  '2.4': 2400,
  '5': 5200
}

/** 距离功率损耗系数 N（ITU-R P.1238 位置通用模型：2.4GHz 28 / 5GHz 30，dB 每十倍距离） */
export const WIFI_PATH_LOSS_EXPONENT: Record<WifiBand, number> = {
  '2.4': 28,
  '5': 30
}

/** 固定线缆/缝隙损耗 L_f（模型默认 0 dB） */
export const WIFI_FIXED_LOSS_DB = 0

/** 2.4G 非重叠信道 */
export const WIFI_CHANNELS_24 = [1, 6, 11] as const
/** 5G 非重叠信道 */
export const WIFI_CHANNELS_5 = [36, 40, 44, 48, 149, 153, 157, 161] as const

/** 信道冲突判定距离（米） */
export const WIFI_CONFLICT_DIST_M: Record<WifiBand, number> = {
  '2.4': 15,
  '5': 20
}

/** 墙体/门窗材质衰减 dB 表（按频段）。未知/空材质取 UNKNOWN 行。 */
export const WALL_ATTENUATION_DB: Record<WifiBand, Record<string, number>> = {
  '2.4': {
    drywall: 3,
    brick: 8,
    concrete: 12,
    rc: 15,
    glass: 3,
    low_e: 8,
    wood_door: 4,
    metal_door: 12,
    aluminum: 4,
    unknown: 8
  },
  '5': {
    drywall: 5,
    brick: 12,
    concrete: 18,
    rc: 22,
    glass: 5,
    low_e: 12,
    wood_door: 6,
    metal_door: 18,
    aluminum: 6,
    unknown: 12
  }
}

/** 门（关闭）缺省材质衰减键 */
export const DOOR_DEFAULT_MATERIAL = 'wood_door'
/** 窗缺省材质衰减键 */
export const WINDOW_DEFAULT_MATERIAL = 'aluminum'

/** 取某频段某材质的衰减 dB；空/未知回退 unknown。 */
export function wallAttenuationDb(band: WifiBand, material?: string | null): number {
  const table = WALL_ATTENUATION_DB[band]
  const key = (material || '').trim().toLowerCase()
  if (key && Object.prototype.hasOwnProperty.call(table, key)) return table[key]
  return table.unknown
}

/** 工程默认值：层高（米） */
export const DEFAULT_CEILING_HEIGHT_M = 2.8
/** 工程默认值：维护系数 */
export const DEFAULT_MAINTENANCE_FACTOR = 0.8
