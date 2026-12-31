/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** 厂商预设（内置常量，不落库） */
export interface AgentLlmProviderVO {
  provider: string
  label: string
  /** cloud 云端 / local 本地 */
  deployType: string
  domestic: boolean
  needApiKey: boolean
  baseUrl: string
  models: string[]
  tip: string
}

/** 模型配置（列表行 / 详情） */
export interface AgentLlmConfigVO {
  id?: number
  name?: string
  provider?: string
  providerLabel?: string
  deployType?: string
  isDefault?: boolean
  enabled?: boolean
  baseUrl?: string
  /** 只返回掩码，如 ****a1b2 */
  apiKeyMask?: string
  apiKeyConfigured?: boolean
  model?: string
  temperature?: number
  maxTokens?: number
  systemPrompt?: string
  /** 可操作的工具/板块；空表示不限制 */
  allowedTools?: string[]
  allowedToolLabels?: string[]
  remark?: string
  createTime?: string
  updateTime?: string
}

/** 保存请求 */
export interface AgentLlmConfigSaveVO {
  id?: number
  name: string
  provider: string
  deployType?: string
  baseUrl: string
  /** 修改时留空表示不改 */
  apiKey?: string
  model: string
  temperature?: number
  maxTokens?: number
  systemPrompt?: string
  allowedTools?: string[]
  enabled?: boolean
  remark?: string
}

/** 连接测试结果 */
export interface AgentLlmTestResult {
  success: boolean
  message: string
  latencyMs?: number
  via?: string
  modelCount?: number
  reply?: string
}

// ============ 接口 ============

/** 厂商预设清单 */
export const getLlmProviders = async () => {
  return await request.get<AgentLlmProviderVO[]>({ url: '/saas/agent/llm/providers' })
}

/** 模型配置列表（含停用，默认优先） */
export const getLlmConfigList = async () => {
  return await request.get<AgentLlmConfigVO[]>({ url: '/saas/agent/llm/list' })
}

/** 模型配置详情 */
export const getLlmConfig = async (id: number) => {
  return await request.get<AgentLlmConfigVO>({ url: '/saas/agent/llm/get', params: { id } })
}

/** 新增模型配置（第一条自动成为默认） */
export const createLlmConfig = async (data: AgentLlmConfigSaveVO) => {
  return await request.post<number>({ url: '/saas/agent/llm/create', data })
}

/** 修改模型配置（apiKey 留空表示不改） */
export const updateLlmConfig = async (data: AgentLlmConfigSaveVO) => {
  return await request.put<boolean>({ url: '/saas/agent/llm/update', data })
}

/** 删除模型配置 */
export const deleteLlmConfig = async (id: number) => {
  return await request.delete<boolean>({ url: '/saas/agent/llm/delete', params: { id } })
}

/** 启用 / 停用 */
export const updateLlmEnabled = async (id: number, enabled: boolean) => {
  return await request.put<boolean>({
    url: '/saas/agent/llm/update-enabled',
    params: { id, enabled }
  })
}

/** 设为默认模型 */
export const setLlmDefault = async (id: number) => {
  return await request.put<boolean>({ url: '/saas/agent/llm/set-default', params: { id } })
}

/** 测试连接 */
export const testLlmConnection = async (id: number) => {
  return await request.get<AgentLlmTestResult>({ url: '/saas/agent/llm/test', params: { id } })
}
