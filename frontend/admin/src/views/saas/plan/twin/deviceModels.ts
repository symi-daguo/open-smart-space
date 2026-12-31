/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 3D 设备造型目录与选择
 *
 * 点位在产品库里有多种外观（吊球灯 / 吸顶灯 / 灯带 / 射灯，壁挂空调 / 风管机，
 * 布艺帘 / 百叶帘）；在 HTML PPT 的 3D 交互页里可以按点位挑选最贴近现场的造型。
 * 造型偏好只影响前端 3D 视觉，不改变方案/控制数据，保存在浏览器 localStorage 中。
 */

export interface DeviceModelOption {
  id: string
  label: string
}

export const DEVICE_MODEL_CATALOG: Record<string, DeviceModelOption[]> = {
  light: [
    { id: 'pendant', label: '吊球灯' },
    { id: 'dome', label: '吸顶灯' },
    { id: 'strip', label: '线性灯带' },
    { id: 'spot', label: '嵌入式射灯' }
  ],
  climate: [
    { id: 'wall', label: '壁挂空调' },
    { id: 'cassette', label: '嵌入式风管机' }
  ],
  cover: [
    { id: 'curtain', label: '布艺窗帘' },
    { id: 'blind', label: '百叶帘' }
  ]
}

export const DEFAULT_DEVICE_MODEL: Record<string, string> = {
  light: 'pendant',
  climate: 'wall',
  cover: 'curtain'
}

export const deviceModelStoragePrefix = 'oss-twin-models:'

export const getDeviceModelOptions = (adapter?: string): DeviceModelOption[] => {
  const key = String(adapter || '').toLowerCase()
  return DEVICE_MODEL_CATALOG[key] || []
}

export const resolveDeviceModel = (adapter?: string, model?: string): string => {
  const key = String(adapter || '').toLowerCase()
  const options = DEVICE_MODEL_CATALOG[key]
  if (!options) return ''
  if (model && options.some((o) => o.id === model)) return model
  return DEFAULT_DEVICE_MODEL[key] || options[0].id
}

export const deviceModelLabel = (adapter?: string, model?: string): string => {
  const id = resolveDeviceModel(adapter, model)
  const hit = getDeviceModelOptions(adapter).find((o) => o.id === id)
  return hit?.label || ''
}

export const loadDeviceModelPrefs = (planKey: string): Record<string, string> => {
  if (typeof localStorage === 'undefined' || !planKey) return {}
  try {
    const raw = localStorage.getItem(deviceModelStoragePrefix + planKey)
    if (!raw) return {}
    const parsed = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object') return {}
    const out: Record<string, string> = {}
    for (const [k, v] of Object.entries(parsed)) {
      if (typeof v === 'string' && v) out[k] = v
    }
    return out
  } catch {
    return {}
  }
}

export const saveDeviceModelPrefs = (planKey: string, prefs: Record<string, string>) => {
  if (typeof localStorage === 'undefined' || !planKey) return
  try {
    localStorage.setItem(deviceModelStoragePrefix + planKey, JSON.stringify(prefs || {}))
  } catch {
    // 隐私模式 / 配额满时忽略，造型只在当前会话生效
  }
}