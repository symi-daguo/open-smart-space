/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** 能力状态：available 已连接 / not_configured 未配置 / unavailable 不可用 */
export type AiCapabilityStatusValue = 'available' | 'not_configured' | 'unavailable'

/** 单个能力的状态项（后端 status 接口返回） */
export interface AiCapabilityItem {
  /** available / not_configured / unavailable；缺失按 not_configured 处理 */
  status: AiCapabilityStatusValue
  /** 后端文案：已连接 / 未配置 / 不可用 */
  statusText: string
  provider?: string
  model?: string
  latencyMs?: number
}

/** GET /saas/ai/capability/status 响应 */
export interface AiCapabilityStatusVO {
  checkedAt: number
  llm: AiCapabilityItem
  asr: AiCapabilityItem
  ocr: AiCapabilityItem
}

/** GET /saas/ai/capability/list 响应行 */
export interface AiCapabilityVO {
  capability: 'llm' | 'asr' | 'ocr'
  capabilityName: string
  provider: string
  baseUrl: string
  model: string
  /** 已保存密钥掩码，未配置为空 */
  apiKeyMasked: string
  timeoutMs: number
  enabled: boolean
  configured: boolean
  /** 附加配置 JSON 文本（llm 可填 inputPricePer1k/outputPricePer1k） */
  extra: string
  remark: string
  updateTime?: number
}

/** PUT /saas/ai/capability/save 请求体 */
export interface AiCapabilitySaveVO {
  capability: 'llm' | 'asr' | 'ocr'
  provider: string
  baseUrl: string
  /** 留空 = 保留原值；传 '__CLEAR__' 表示清空已保存密钥 */
  apiKey: string
  model: string
  timeoutMs: number
  enabled: boolean
  extra: string
  remark: string
}

/** 清除密钥的固定标识（与后端约定） */
export const AI_CLEAR_KEY = '__CLEAR__'

// ============ 接口 ============

/** 查询 AI 能力状态（大模型 / 语音转写 / 票据识别） */
export const getAiCapabilityStatus = async () => {
  return await request.get<AiCapabilityStatusVO>({ url: '/saas/ai/capability/status' })
}

/** 查询 AI 能力配置清单（含已保存密钥掩码） */
export const listAiCapabilities = async () => {
  return await request.get<AiCapabilityVO[]>({ url: '/saas/ai/capability/list' })
}

/** 保存单个 AI 能力配置（apiKey 留空不改；清除传 '__CLEAR__'） */
export const saveAiCapability = async (data: AiCapabilitySaveVO) => {
  return await request.put<boolean>({ url: '/saas/ai/capability/save', data })
}
