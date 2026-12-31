/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** frp 服务端（authToken 是掩码，永远拿不到明文） */
export interface FrpServerVO {
  id?: number
  name: string
  /** 公网 IP 或域名，不带协议头 */
  serverAddr: string
  serverPort?: number
  dashboardPort?: number
  /** 掩码，如 abcd12***wxyz；不要把这个值再提交回去 */
  authToken?: string
  authTokenConfigured?: boolean
  vhostHttpPort?: number
  remotePortStart?: number
  remotePortEnd?: number
  portCapacity?: number
  /** 1 启用 0 停用 */
  status?: number
  remark?: string
  createTime?: string
  updateTime?: string
}

/** 端口池使用情况 */
export interface FrpPortUsageVO {
  serverId: number
  serverName: string
  portStart: number
  portEnd: number
  totalCount: number
  usedCount: number
  availableCount: number
  /** 百分比 0~100 */
  usageRate: number
  usedPorts: number[]
}

/** 客户端配置（content 里是明文 token，别外传） */
export interface FrpConfigVO {
  format: 'toml' | 'ini'
  content: string
  filename: string
  accessUrl?: string
  remotePort?: number
}

/** 单条隧道 */
export interface FrpTunnelVO {
  instanceId: number
  instanceName: string
  serverId?: number
  serverName?: string
  remotePort?: number
  accessUrl?: string
  status?: number
  message?: string
  lastSeen?: string
}

export interface FrpOverviewVO {
  totalCount: number
  onlineCount: number
  disconnectedCount: number
  notConfiguredCount: number
  clientNotStartedCount: number
  tunnels: FrpTunnelVO[]
}

// ============ 常量 ============

/** frp_status：0 未配置 / 1 配置已生成 / 2 在线 / 3 断开 / 4 客户端未启动 */
export const FRP_STATUS = {
  0: { label: '未配置', type: 'info' as const, desc: '还没启用隧道' },
  1: { label: '配置已生成', type: 'warning' as const, desc: '隧道已分配，还没探活' },
  2: { label: '隧道在线', type: 'success' as const, desc: '服务端能访问到 HA（401 也算通）' },
  3: { label: '隧道断开', type: 'danger' as const, desc: '连不上：frpc 没跑或端口未放行' },
  4: { label: '客户端未启动', type: 'warning' as const, desc: '现场 frpc 进程没起来' }
}

export const FRP_SERVER_STATUS = {
  1: { label: '启用', type: 'success' as const },
  0: { label: '停用', type: 'info' as const }
}

// ============ 服务端管理 ============

export const getFrpServerPage = async (params: any) => {
  return await request.get({ url: '/saas/iot/frp/server/page', params })
}

/** 下拉用全量列表 */
export const getFrpServerList = async () => {
  return await request.get({ url: '/saas/iot/frp/server/list' })
}

export const getFrpServer = async (id: number) => {
  return await request.get({ url: '/saas/iot/frp/server/get?id=' + id })
}

export const createFrpServer = async (data: FrpServerVO) => {
  return await request.post({ url: '/saas/iot/frp/server/create', data })
}

/** authToken 留空表示不修改（详情接口回的是掩码） */
export const updateFrpServer = async (data: FrpServerVO) => {
  return await request.put({ url: '/saas/iot/frp/server/update', data })
}

export const deleteFrpServer = async (id: number) => {
  return await request.delete({ url: '/saas/iot/frp/server/delete?id=' + id })
}

export const getPortUsage = async (serverId: number) => {
  return await request.get({ url: '/saas/iot/frp/server/port-usage?serverId=' + serverId })
}

// ============ 隧道 ============

/** 启用隧道：服务端会自动分配端口并回填 access_url，返回 TOML 配置 */
export const enableFrp = async (instanceId: number, serverId: number) => {
  return await request.post({
    url: `/saas/iot/frp/enable?instanceId=${instanceId}&serverId=${serverId}`
  })
}

export const disableFrp = async (instanceId: number) => {
  return await request.post({ url: `/saas/iot/frp/disable?instanceId=${instanceId}` })
}

/** 查看配置：纯生成不落库；content 含明文 token */
export const getFrpConfig = async (instanceId: number, format: 'toml' | 'ini' = 'toml') => {
  return await request.get({
    url: `/saas/iot/frp/config?instanceId=${instanceId}&format=${format}`
  })
}

/** 刷新隧道状态：探活 access_url 的 /api/ */
export const refreshFrpStatus = async (instanceId: number) => {
  return await request.post({ url: `/saas/iot/frp/${instanceId}/refresh-status` })
}

export const getFrpOverview = async () => {
  return await request.get({ url: '/saas/iot/frp/overview' })
}
