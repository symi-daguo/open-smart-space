/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 设备实体（本地状态影子） */
export interface IotDeviceVO {
  id?: number
  instanceId?: number
  /** 联表填充：实例名 */
  instanceName?: string
  entityId?: string
  friendlyName?: string
  domain?: string
  deviceClass?: string
  areaName?: string
  manufacturer?: string
  model?: string
  productId?: number
  /** 联表填充：产品名 */
  productName?: string
  projectId?: number
  roomName?: string
  /** 状态快照，不是实时值 */
  state?: string
  attributes?: string
  available?: boolean
  lastChanged?: string
  lastSynced?: string
  remark?: string
  createTime?: string
}

/** 同步结果 */
export interface DeviceSyncVO {
  total: number
  inserted: number
  updated: number
  skipped: number
  durationMs?: number
}

/** 统计结果 */
export interface DeviceStatisticsVO {
  total: number
  linkedCount: number
  unlinkedCount: number
  domainCounts: { domain: string; count: number }[]
}

/** 批量关联入参 */
export interface DeviceBindVO {
  deviceIds: number[]
  projectId: number
  roomName?: string
}

/**
 * 支持的域
 *
 * 后端同步只认这 10 个域（白名单），前端下拉也用同一份，
 * 免得出现「列表里能筛 light、但同步根本不会入库」这种对不上的情况。
 */
export const DEVICE_DOMAINS = [
  { value: 'light', label: '灯光' },
  { value: 'switch', label: '开关' },
  { value: 'cover', label: '窗帘' },
  { value: 'climate', label: '空调' },
  { value: 'fan', label: '风扇' },
  { value: 'media_player', label: '影音' },
  { value: 'sensor', label: '传感器' },
  { value: 'binary_sensor', label: '二元传感器' },
  { value: 'lock', label: '门锁' },
  { value: 'vacuum', label: '扫地机' }
]

export const domainLabel = (domain?: string) =>
  DEVICE_DOMAINS.find((d) => d.value === domain)?.label || domain || '—'

/**
 * 状态展示
 *
 * HA 的 state 是任意字符串（on / off / 25.5 / heat / open），
 * 这里只做「一眼看出开还是关」的粗分类，不追求覆盖所有域。
 */
export const stateTagType = (
  state?: string
): 'success' | 'info' | 'danger' | 'primary' => {
  if (!state) return 'info'
  if (state === 'unavailable') return 'danger'
  if (['on', 'open', 'home', 'heat', 'cool', 'auto', 'cleaning'].includes(state)) return 'success'
  if (['off', 'closed', 'idle', 'docked'].includes(state)) return 'info'
  return 'primary'
}

// ============ 接口 ============

export const getDevicePage = async (params: any) => {
  return await request.get({ url: '/saas/iot/device/page', params })
}

export const getDevice = async (id: number) => {
  return await request.get({ url: '/saas/iot/device/get?id=' + id })
}

/** 从 HA 同步设备：会打一次 HA 的 /api/states，实例要在「HA 实例」里配好令牌 */
export const syncDevices = async (instanceId: number) => {
  return await request.post({ url: '/saas/iot/device/sync?instanceId=' + instanceId })
}

/** 只改本地维护字段：显示名 / 关联产品 / 关联项目 / 房间 / 备注 */
export const updateDevice = async (data: IotDeviceVO) => {
  return await request.put({ url: '/saas/iot/device/update', data })
}

/** 回源刷新单台设备状态（列表里的 state 是快照，要实时值就调这个） */
export const refreshDeviceState = async (instanceId: number, entityId: string) => {
  return await request.post({
    url: '/saas/iot/device/refresh-state',
    params: { instanceId, entityId }
  })
}

export const batchBindDevice = async (data: DeviceBindVO) => {
  return await request.put({ url: '/saas/iot/device/batch-bind', data })
}

export const getDeviceStatistics = async () => {
  return await request.get({ url: '/saas/iot/device/statistics' })
}

// ==================== 卡片控制 ====================

/**
 * 控制单个设备
 *
 * 对应 HA 的 POST /api/services/{domain}/{service}。
 * 服务名是白名单，不是任意透传（后端会校验 domain + service 组合）。
 */
export const controlDevice = async (data: {
  deviceId: number
  service: string
  data?: Record<string, any>
}) => {
  return await request.post({ url: '/saas/iot/device/control', data })
}

/**
 * 设备下拉选项（给告警规则等选择器用）
 *
 * 后端带 keyword 模糊匹配 friendlyName / entityId，limit 上限 200。
 * 库里 1.2 万台设备，不要不带 keyword 就去拉全量。
 */
export const getDeviceSimpleList = async (params?: { keyword?: string; limit?: number }) => {
  return await request.get({ url: '/saas/iot/device/list-all-simple', params })
}
