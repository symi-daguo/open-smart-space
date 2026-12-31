/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 设计器常量：点位类型
 *
 * 前端图标一律用 Element Plus 图标组件（绝不 emoji）：
 * 这里直接把组件对象导出来，画布/面板/属性面板共用同一份映射，
 * 三处各写一遍迟早会出现「面板上是灯、画布上画成星星」。
 */
import {
  Connection,
  Grid,
  Lightning,
  Monitor,
  Odometer,
  Star,
  Sunny,
  SwitchButton,
  WindPower
} from '@element-plus/icons-vue'

export interface PointTypeMeta {
  value: number
  label: string
  icon: string
  color: string
}

export const POINT_TYPES: PointTypeMeta[] = [
  { value: 1, label: '灯', icon: 'Sunny', color: '#f59e0b' },
  { value: 2, label: '开关', icon: 'SwitchButton', color: '#4f46e5' },
  { value: 3, label: '插座', icon: 'Lightning', color: '#0ea5e9' },
  { value: 4, label: '传感器', icon: 'Odometer', color: '#10b981' },
  { value: 5, label: '窗帘', icon: 'Grid', color: '#8b5cf6' },
  { value: 6, label: '空调', icon: 'WindPower', color: '#06b6d4' },
  { value: 7, label: '面板', icon: 'Monitor', color: '#64748b' },
  { value: 8, label: '其他', icon: 'Star', color: '#94a3b8' },
  /** 无线 AP（WiFi 接入点） */
  { value: 9, label: 'AP', icon: 'Connection', color: '#0d9488' }
]

export const POINT_TYPE_FALLBACK = POINT_TYPES[POINT_TYPES.length - 1]

export const pointTypeMeta = (type?: number | null): PointTypeMeta =>
  POINT_TYPES.find((t) => t.value === type) || POINT_TYPE_FALLBACK

/** 点位类型 → Element Plus 图标组件 */
const POINT_ICONS: Record<number, any> = {
  1: Sunny,
  2: SwitchButton,
  3: Lightning,
  4: Odometer,
  5: Grid,
  6: WindPower,
  7: Monitor,
  8: Star,
  9: Connection
}

export const pointIcon = (type?: number | null) => POINT_ICONS[type ?? 8] || Star

/**
 * 房间轮廓填充
 *
 * 12% 太厚了：底图墙线被压得发灰，用户看不清户型本身（实测反馈「户型图有问题」）。
 * 降到 5%，只在选中时加深到 16% —— 房间的边界靠描边表达，填充只做「这块属于这个房间」的暗示。
 */
export const ROOM_FILL = 'rgba(79, 70, 229, 0.05)'
export const ROOM_STROKE = 'rgba(79, 70, 229, 0.55)'
export const ROOM_FILL_SELECTED = 'rgba(79, 70, 229, 0.16)'
