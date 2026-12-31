/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** HA 实例（接口返回的 accessToken 是掩码，永远拿不到明文） */
export interface HaInstanceVO {
  id?: number
  name: string
  baseUrl: string
  /** 掩码，如 eyJhbG***ab12；不要把这个值再提交回去 */
  accessToken?: string
  accessTokenConfigured?: boolean
  location?: string
  version?: string
  /** 0 未连接 1 在线 2 离线 3 异常 */
  status?: number
  lastHeartbeat?: string
  lastError?: string
  frpConfig?: string
  /** 仅「生成 frp 配置」接口返回 */
  frpConfigText?: string
  /** 仅「生成 frp 配置」接口返回：toml / ini */
  frpConfigFormat?: string
  remark?: string
  createTime?: string
  updateTime?: string
}

/** 连接测试 / 健康检查的单条结果 */
export interface HaInstanceTestVO {
  id: number
  name: string
  success: boolean
  message: string
  status: number
  version?: string
  lastHeartbeat?: string
  costMillis?: number
}

export interface FrpConfigReq {
  serverAddr: string
  /** 默认 7000 */
  serverPort?: number
  remotePort: number
  /** 配置格式：toml（frp 0.52+，默认）/ ini（0.51 及以前） */
  format?: 'toml' | 'ini'
}

// ============ 常量 ============

export const INSTANCE_STATUS = {
  0: { label: '未连接', type: 'info' as const, desc: '还没测过，或没配令牌' },
  1: { label: '在线', type: 'success' as const, desc: '最近一次测试成功' },
  2: { label: '离线', type: 'danger' as const, desc: '网络不通：超时 / 拒绝 / 域名解析失败' },
  3: { label: '异常', type: 'warning' as const, desc: '网络通但配置不对：令牌错、地址不是 HA' }
}

// ============ 实例 CRUD ============

export const getInstancePage = async (params: any) => {
  return await request.get({ url: '/saas/iot/instance/page', params })
}

export const getInstance = async (id: number) => {
  return await request.get({ url: '/saas/iot/instance/get?id=' + id })
}

/** 设备表单的「所属实例」下拉 */
export const getInstanceSimpleList = async () => {
  return await request.get({ url: '/saas/iot/instance/list-all-simple' })
}

export const createInstance = async (data: HaInstanceVO) => {
  return await request.post({ url: '/saas/iot/instance/create', data })
}

export const updateInstance = async (data: HaInstanceVO) => {
  return await request.put({ url: '/saas/iot/instance/update', data })
}

/**
 * 单独改令牌
 *
 * 令牌和普通字段分开走两个接口：列表/详情返回的是掩码，
 * 混在 update 里提交会把真令牌冲成 "eyJhbG***ab12"。
 * 令牌走 body 不走 query —— query 会进 nginx access log。
 */
export const updateInstanceToken = async (id: number, accessToken: string) => {
  return await request.put({
    url: '/saas/iot/instance/update-token',
    data: { id, accessToken }
  })
}

export const deleteInstance = async (id: number) => {
  return await request.delete({ url: '/saas/iot/instance/delete?id=' + id })
}

// ============ 连接测试 ============

export const testInstance = async (id: number) => {
  return await request.post({ url: `/saas/iot/instance/${id}/test` })
}

export const healthCheck = async () => {
  return await request.post({ url: '/saas/iot/instance/health-check' })
}

// ============ frp ============

export const generateFrpConfig = async (id: number, data: FrpConfigReq) => {
  return await request.post({ url: `/saas/iot/instance/${id}/frp-config`, data })
}
