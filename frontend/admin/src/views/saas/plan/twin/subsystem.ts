/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 子系统分类：把方案点位映射到 ha-digital-twin 规格里的 12 类左侧栏
 *
 * 映射只依赖已有数据（deviceVisual.domain / pointType / 产品名），不新增后端字段。
 * 无匹配项的分类仍保留图标（空态可点，布局不跳动），与规格 07 §4.8 一致。
 */
import type { TwinAdapter } from './types'

export type SubsystemId =
  | 'floor'
  | 'camera'
  | 'control_panel'
  | 'lighting'
  | 'hvac'
  | 'curtain'
  | 'door_window'
  | 'access'
  | 'smoke'
  | 'water_leak'
  | 'water_valve'
  | 'network'

export interface SubsystemDef {
  id: SubsystemId
  label: string
  icon: string
}

export const SUBSYSTEMS: SubsystemDef[] = [
  { id: 'floor', label: '楼层平面', icon: 'mdi:floor-plan' },
  { id: 'camera', label: '监控摄像头', icon: 'mdi:cctv' },
  { id: 'control_panel', label: '控制面板', icon: 'mdi:dialpad' },
  { id: 'lighting', label: '照明系统', icon: 'mdi:lightbulb-group-outline' },
  { id: 'hvac', label: '暖通系统', icon: 'mdi:air-conditioner' },
  { id: 'curtain', label: '电动窗帘', icon: 'mdi:curtains' },
  { id: 'door_window', label: '门窗传感', icon: 'mdi:door-open' },
  { id: 'access', label: '门禁门铃', icon: 'mdi:door-closed-lock' },
  { id: 'smoke', label: '烟雾报警', icon: 'mdi:smoke-detector-variant' },
  { id: 'water_leak', label: '水浸报警', icon: 'mdi:water-alert-outline' },
  { id: 'water_valve', label: '水路阀门', icon: 'mdi:valve' },
  { id: 'network', label: '无线覆盖', icon: 'mdi:wifi' }
]

export const SUBSYSTEM_LABEL: Record<string, string> = SUBSYSTEMS.reduce(
  (acc, s) => {
    acc[s.id] = s.label
    return acc
  },
  {} as Record<string, string>
)

export const SUBSYSTEM_ICON: Record<string, string> = SUBSYSTEMS.reduce(
  (acc, s) => {
    acc[s.id] = s.icon
    return acc
  },
  {} as Record<string, string>
)

/** 点位类型 → 显示图标（可复用设计器既有常量，避免重复维护一套枚举） */
export const DOMAIN_ICON: Record<string, string> = {
  light: 'mdi:lightbulb-outline',
  switch: 'mdi:toggle-switch-outline',
  cover: 'mdi:curtains',
  climate: 'mdi:air-conditioner',
  fan: 'mdi:fan',
  camera: 'mdi:cctv',
  lock: 'mdi:lock-outline',
  sensor: 'mdi:thermometer',
  binary_sensor: 'mdi:check-circle-outline',
  media_player: 'mdi:television',
  valve: 'mdi:valve',
  scene: 'mdi:palette-outline'
}

const ADAPTER_TO_DOMAIN: Record<string, string> = {
  light: 'light',
  switch: 'switch',
  cover: 'cover',
  climate: 'climate',
  fan: 'fan',
  camera: 'camera',
  lock: 'lock',
  sensor: 'sensor',
  binary_sensor: 'binary_sensor',
  media_player: 'media_player',
  valve: 'valve',
  scene: 'scene',
  script: 'scene',
  button: 'scene'
}

export const adapterFromDomain = (domain?: string | null): TwinAdapter => {
  switch ((domain || '').toLowerCase()) {
    case 'light':
      return 'light'
    case 'cover':
      return 'cover'
    case 'climate':
      return 'climate'
    case 'fan':
      return 'fan'
    case 'camera':
      return 'camera'
    case 'lock':
      return 'lock'
    case 'sensor':
      return 'sensor'
    case 'binary_sensor':
      return 'binary_sensor'
    case 'media_player':
      return 'media_player'
    case 'valve':
      return 'valve'
    default:
      return 'switch'
  }
}

export const domainFromAdapter = (adapter?: string | null): string => {
  return ADAPTER_TO_DOMAIN[String(adapter || '').toLowerCase()] || 'switch'
}

/**
 * 一个点位属于哪一类子系统
 *
 * 判定顺序：产品名关键词（最精确，如「烟雾报警器」）→ domain → pointType。
 * 顺序不能颠倒：一只是 sensor 域的温度计和一只 smoke 报警器在 domain 上都是 sensor。
 */
export const classifyItem = (item: any, adapter?: string | null): SubsystemId => {
  const name = `${item?.productName || ''} ${item?.productModel || ''} ${item?.remark || ''}`
  const low = name.toLowerCase()
  if (/摄像|监控|camera/.test(low)) return 'camera'
  if (/烟雾|烟感|燃气|smoke/.test(low)) return 'smoke'
  if (/水浸|漏水|溢水|leak/.test(low)) return 'water_leak'
  if (/水阀|总阀|阀门|阀|valve/.test(low)) return 'water_valve'
  if (/门磁|窗磁|门窗|开门|门传感器|window|door sensor/.test(low)) return 'door_window'
  if (/门锁|门禁|可视对讲|lock|access/.test(low)) return 'access'
  if (/路由|无线|wifi|网络|ap\b|mesh|网关/.test(low)) return 'network'
  if (/窗帘|卷帘|纱帘|curtain|shade/.test(low)) return 'curtain'
  if (/温湿度|温度|湿度|thermostat|humidity/.test(low)) return 'hvac'

  const domain = String(item?.deviceVisual?.domain || item?.deviceDomain || adapter || '').toLowerCase()
  if (domain === 'camera') return 'camera'
  if (domain === 'light') return 'lighting'
  if (domain === 'climate' || domain === 'fan') return 'hvac'
  if (domain === 'cover') return 'curtain'
  if (domain === 'lock') return 'access'
  if (domain === 'valve') return 'water_valve'
  if (domain === 'sensor' || domain === 'binary_sensor') return 'door_window'

  const pt = Number(item?.pointType)
  if (pt === 1) return 'lighting'
  if (pt === 5) return 'curtain'
  if (pt === 6) return 'hvac'
  if (pt === 4) return 'door_window'
  return 'control_panel'
}

/**
 * 归一化 stateText 里可能出现的「本地模拟」提示：不改状态值，只给 UI 统一口径
 */
export const sourceLabel = (visual: any): string => {
  if (!visual) return '未绑定设备'
  if (visual.available === false) return '不可用'
  return visual.source === 'ha' ? 'Home Assistant' : '本地模拟'
}