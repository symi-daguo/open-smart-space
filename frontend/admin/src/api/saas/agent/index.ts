/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** API Key（列表行，永远拿不到明文与 hash） */
export interface AgentKeyVO {
  id?: number
  robotUserId?: number
  /** 打码后的前缀，如 sk-01234567**** */
  keyPrefix?: string
  name?: string
  expiresAt?: string
  lastUsedAt?: string
  ipWhitelist?: string
  rateLimit?: number
  /** 0 正常 1 停用 */
  status?: number
  expired?: boolean
  createTime?: string
}

export interface AgentKeyCreateReq {
  robotUserId: number
  name?: string
  expiresAt?: string
  ipWhitelist?: string
  rateLimit?: number
}

/** 创建响应：明文只在这里出现一次 */
export interface AgentKeyCreateResp {
  id: number
  plainKey: string
  keyPrefix: string
  name?: string
  expiresAt?: string
}

export interface AgentToolVO {
  id?: number
  robotUserId?: number
  toolName: string
  label?: string
  /** low / medium / high */
  riskLevel?: string
  description?: string
  enabled?: boolean
  needConfirm?: boolean
  /** 所属板块编码，来自后端板块注册表 */
  module?: string
  moduleName?: string
  /** 板块被关闭时，工具不允许授权与调用 */
  moduleEnabled?: boolean
}

export interface AgentToolCatalogVO {
  toolName: string
  label: string
  riskLevel: string
  description?: string
  needConfirm?: boolean
  module?: string
  moduleName?: string
  moduleEnabled?: boolean
}

export interface AgentPolicyVO {
  id?: number
  robotUserId?: number
  /** false 表示还没配过，下面字段是后端给的默认值 */
  configured?: boolean
  timeWindow?: string
  maxBatchSize?: number
  dailyQuota?: number
  status?: number
}

export interface AgentAuditVO {
  id?: number
  apiKeyId?: number
  keyName?: string
  toolName?: string
  paramsDigest?: string
  /** 被操作的业务对象主键（设备/场景/凭证 id），只读查询为空 */
  bizId?: number
  resultCode?: number
  costMs?: number
  ip?: string
  createTime?: string
}

// ============ 常量 ============

export const KEY_STATUS = {
  0: { label: '正常', type: 'success' as const },
  1: { label: '停用', type: 'info' as const }
}

export const RISK_LEVEL = {
  low: { label: '低', type: 'success' as const },
  medium: { label: '中', type: 'warning' as const },
  high: { label: '高', type: 'danger' as const }
}

export const RISK_LEVEL_ORDER: Record<string, number> = { high: 0, medium: 1, low: 2 }

// ============ API Key ============

export const getKeyPage = async (params: any) => {
  return await request.get({ url: '/saas/agent/key/page', params })
}

/** 返回的 plainKey 只出现这一次，关掉就取不回来 */
export const createKey = async (data: AgentKeyCreateReq): Promise<AgentKeyCreateResp> => {
  return await request.post({ url: '/saas/agent/key/create', data })
}

export const updateKeyStatus = async (id: number, status: number) => {
  return await request.put({ url: `/saas/agent/key/update-status?id=${id}&status=${status}` })
}

export const deleteKey = async (id: number) => {
  return await request.delete({ url: '/saas/agent/key/delete?id=' + id })
}

/** 校验明文 key：返回机器人账号编号，失败为 null（不给失败原因） */
export const verifyKey = async (plainKey: string, ip?: string): Promise<number | null> => {
  return await request.post({ url: '/saas/agent/key/verify', data: { plainKey, ip } })
}

// ============ 工具授权 ============

export const getToolCatalog = async (): Promise<AgentToolCatalogVO[]> => {
  return await request.get({ url: '/saas/agent/tool/catalog' })
}

export const getToolList = async (robotUserId: number): Promise<AgentToolVO[]> => {
  return await request.get({ url: '/saas/agent/tool/list', params: { robotUserId } })
}

/** 整体覆盖：提交的就是保存后生效的全部工具 */
export const saveTools = async (data: { robotUserId: number; tools: AgentToolVO[] }) => {
  return await request.put({ url: '/saas/agent/tool/save', data })
}

// ============ 调用策略 ============

export const getPolicy = async (robotUserId: number): Promise<AgentPolicyVO> => {
  return await request.get({ url: '/saas/agent/policy/get', params: { robotUserId } })
}

export const savePolicy = async (data: AgentPolicyVO & { robotUserId: number }) => {
  return await request.put({ url: '/saas/agent/policy/save', data })
}

// ============ 审计日志（只读） ============

export const getAuditPage = async (params: any) => {
  return await request.get({ url: '/saas/agent/audit/page', params })
}

// ============ 工具权限总览（只读） ============

export interface AgentAccessToolItem {
  toolName: string
  label: string
  module?: string
  moduleName?: string
  moduleEnabled?: boolean
  riskLevel?: string
  needConfirm?: boolean
  /** 站内助手是否会暴露（任一启用的模型配置放行且板块未关闭） */
  chatExposed?: boolean
  /** 低风险只读工具：allowed_tools 为空时「最小集」默认就会带上 */
  chatDefault?: boolean
  chatConfigNames?: string[]
  keyGrantCount?: number
  keyNames?: string[]
}

export interface AgentAccessOverviewVO {
  tools: AgentAccessToolItem[]
  keyCount: number
  enabledKeyCount: number
  enabledLlmCount: number
}

export const getToolAccessOverview = async (): Promise<AgentAccessOverviewVO> => {
  return await request.get({ url: '/saas/agent/tool/access-overview' })
}
