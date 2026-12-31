/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 常量 ============

export const SCENE_STATUS = {
  0: { label: '草稿', type: 'info' as const, desc: '还没发布，不能下发' },
  1: { label: '已发布', type: 'success' as const, desc: '可以下发' },
  2: { label: '已停用', type: 'warning' as const, desc: '暂时不让用，历史下发记录仍保留' }
}

export const DISPATCH_STATUS = {
  0: { label: '待下发', type: 'info' as const },
  1: { label: '下发中', type: 'warning' as const },
  2: { label: '成功', type: 'success' as const },
  3: { label: '部分失败', type: 'warning' as const },
  4: { label: '全部失败', type: 'danger' as const }
}

/** 场景分类，顺序与后端 SceneServiceImpl.CATEGORIES 保持一致 */
export const SCENE_CATEGORIES = [
  '回家', '离家', '观影', '就餐', '睡眠', '起夜', '会客', '晨起', '安防', '全屋', '自定义'
]

/** 常用域，编辑器里作为下拉建议；HA 支持什么就能填什么，允许自由输入 */
export const HA_DOMAINS = [
  'light',
  'switch',
  'cover',
  'climate',
  'media_player',
  'fan',
  'vacuum',
  'lock',
  'scene',
  'script',
  'automation',
  'button'
]

/** 常见域的常用服务，同样只是建议项 */
export const HA_SERVICES: Record<string, string[]> = {
  light: ['turn_on', 'turn_off', 'toggle'],
  switch: ['turn_on', 'turn_off', 'toggle'],
  cover: ['open_cover', 'close_cover', 'stop_cover', 'set_cover_position', 'set_cover_tilt_position'],
  climate: ['turn_on', 'turn_off', 'set_temperature', 'set_hvac_mode', 'set_fan_mode'],
  media_player: ['turn_on', 'turn_off', 'media_play', 'media_pause', 'volume_set', 'volume_mute'],
  fan: ['turn_on', 'turn_off', 'set_percentage', 'set_preset_mode'],
  vacuum: ['start', 'pause', 'stop', 'return_to_base', 'locate'],
  lock: ['lock', 'unlock', 'open'],
  scene: ['turn_on'],
  script: ['turn_on', 'turn_off'],
  automation: ['trigger', 'turn_on', 'turn_off'],
  button: ['press']
}

// ============ 类型 ============

/** 单条动作：与后端 definition.actions[] 一一对应 */
export interface SceneAction {
  entityId: string
  domain: string
  service: string
  /** service 的附加参数，如 { brightness: 200 }；变量占位符写成 "{{brightness}}" */
  data?: Record<string, any>
  /** 相对上一条执行完的等待毫秒数 */
  delayMs?: number
}

export interface SceneVO {
  id?: number
  name: string
  category?: string
  description?: string
  /** JSON 字符串，actions 已序列化在内部 */
  definition?: string
  variables?: string
  status?: number
  actionCount?: number
  createTime?: string
  updateTime?: string
  /** 仅预览返回 */
  actions?: SceneAction[]
  payload?: string
  resolvedVariables?: Record<string, any>
}

export interface DispatchVO {
  id?: number
  sceneId?: number
  instanceId?: number
  projectId?: number
  status?: number
  totalActions?: number
  successActions?: number
  failedActions?: number
  errorMsg?: string
  operator?: string
  remark?: string
  dispatchedAt?: string
  finishedAt?: string
  createTime?: string
  /** 仅详情返回 */
  payload?: string
  result?: string
}

// ============ 场景 CRUD ============

export const getScenePage = async (params: any) => {
  return await request.get({ url: '/saas/iot/scene/page', params })
}

export const getScene = async (id: number) => {
  return await request.get({ url: '/saas/iot/scene/get?id=' + id })
}

export const createScene = async (data: any) => {
  return await request.post({ url: '/saas/iot/scene/create', data })
}

export const updateScene = async (data: any) => {
  return await request.put({ url: '/saas/iot/scene/update', data })
}

export const deleteScene = async (id: number) => {
  return await request.delete({ url: '/saas/iot/scene/delete?id=' + id })
}

export const publishScene = async (id: number) => {
  return await request.put({ url: '/saas/iot/scene/publish?id=' + id })
}

export const disableScene = async (id: number) => {
  return await request.put({ url: '/saas/iot/scene/disable?id=' + id })
}

/**
 * 预览：返回变量替换后的实际下发内容，不执行
 *
 * 注意 vars 是 JSON 字符串，axios 会按普通 query 参数编码，
 * 前端不要自己再 encodeURIComponent 一次（会变成双重编码）
 */
export const previewScene = async (id: number, vars?: string) => {
  return await request.get({ url: '/saas/iot/scene/preview', params: { id, vars } })
}

export const getSceneStatistics = async () => {
  return await request.get({ url: '/saas/iot/scene/statistics' })
}

/**
 * 下发场景
 *
 * timeout 必须比后端的 60 秒整体超时更长：后端在串行执行动作，
 * 前端要是 30 秒就断开，会出现「界面报超时、设备其实在陆续响应」的错觉
 */
export const dispatchScene = async (data: any) => {
  return await request.post({ url: '/saas/iot/scene/dispatch', data, timeout: 70000 })
}

// ============ 下发记录 ============

export const getDispatchPage = async (params: any) => {
  return await request.get({ url: '/saas/iot/dispatch/page', params })
}

export const getDispatch = async (id: number) => {
  return await request.get({ url: '/saas/iot/dispatch/get?id=' + id })
}

export const retryDispatch = async (id: number) => {
  return await request.post({ url: '/saas/iot/dispatch/' + id + '/retry', timeout: 70000 })
}
