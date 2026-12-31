/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export const PLAN_STATUS = {
  1: { label: '草稿', type: 'info' as const },
  2: { label: '待签单', type: 'warning' as const },
  3: { label: '已签约', type: 'success' as const },
  4: { label: '施工中', type: 'danger' as const },
  5: { label: '已完工', type: 'info' as const }
}

export interface PlanItemLine {
  id?: string
  roomId?: string
  roomIndex?: number
  roomName?: string
  productId: string
  productName?: string
  productModel?: string
  unit?: string
  quantity: number
  originPrice?: number
  finalPrice?: number
  amount?: number
  isGift?: boolean
  remark?: string
}

export interface PlanRoom {
  id?: string
  name: string
  sort?: number
}

export interface PlanVO {
  id?: string
  deptId?: string
  customerId?: string
  customerName?: string
  customerPhone?: string
  projectName?: string
  planNo?: string
  name: string
  description?: string
  status?: number
  totalAmount?: number
  discount?: number
  finalAmount?: number
  isTemplate?: boolean
  createTime?: string
  /** 与 A 侧 AI 工作台对接的扩展字段（v1.2.0 B-1） */
  aiExtPlanId?: string
  aiCoverUrl?: string
  aiSyncedAt?: string
  rooms?: PlanRoom[]
  items?: PlanItemLine[]
}

/** 方案 AI 生成对接位状态（B-1）：未配置 A 侧服务时 enabled=false，方案页不显示入口 */
export interface PlanAiStatusVO {
  enabled: boolean
  webBaseUrl?: string
}

/** 调用 A 侧生成 AI 方案草稿的回填结果（B-1） */
export interface PlanAiDraftVO {
  planId: string
  aiExtPlanId: string
  aiCoverUrl?: string
  aiSyncedAt?: string
  /** 在 A 中查看方案的链接（未配置 AISERVICE_WEB_BASE_URL 时为空） */
  aiWebUrl?: string
  /** 是否复用之前已同步的 A 方案 */
  reused: boolean
}

/** 成本明细行：赠品行金额为 0 但成本照算，所以毛利一定是负数 */
export interface PlanCostItem {
  productId: string
  productName?: string
  productModel?: string
  quantity: number
  /** 成本价未维护时为 null，前端显示「—」 */
  costPrice?: number | null
  costAmount?: number
  finalPrice?: number
  amount?: number
  grossProfit?: number
  /** 毛利率（%），折后金额为 0（赠品）或成本未维护时为 null */
  grossRate?: number | null
  isGift?: boolean
  priceIsStale?: boolean
}

export interface PlanCostVO {
  planId: string
  planNo?: string
  planName?: string
  customerId?: string
  customerName?: string
  status?: number
  createTime?: string
  totalAmount?: number
  finalAmount?: number
  costAmount?: number
  grossProfit?: number
  /** 毛利率（%），实收或成本为 0 时为 null */
  grossRate?: number | null
  staleCount?: number
  items?: PlanCostItem[]
  warnings?: string[]
}

export const getPlanPage = async (params: any) => {
  return await request.get({ url: '/saas/plan/page', params })
}

export const getPlan = async (id: string) => {
  return await request.get({ url: '/saas/plan/get?id=' + id })
}

export const createPlan = async (data: any) => {
  return await request.post({ url: '/saas/plan/create', data })
}

/** 另存为新方案：复制房间与产品清单，按当前产品价重新算价，不继承户型与点位 */
export const copyPlan = async (data: { planId: string; name?: string; customerId?: number }) => {
  return await request.post({ url: '/saas/plan/copy', data })
}

export const updatePlan = async (data: any) => {
  return await request.put({ url: '/saas/plan/update', data })
}

export const deletePlan = async (id: string) => {
  return await request.delete({ url: '/saas/plan/delete?id=' + id })
}

/** 算价预览：与保存用同一套后端规则，前端不重复实现 */
export const previewPlan = async (data: any) => {
  return await request.post({ url: '/saas/plan/preview', data })
}

/** 单方案成本核算：实收 / 成本 / 毛利 / 毛利率 + 明细 */
export const getPlanCost = async (id: string) => {
  return await request.get({ url: '/saas/plan/cost?id=' + id })
}

/** 方案成本分页：costAmount 由后端一条 SQL 聚合，用于「哪个方案不赚钱」 */
export const getPlanCostPage = async (params: any) => {
  return await request.get({ url: '/saas/plan/cost/page', params })
}

/** 方案 AI 生成对接位状态（B-1，默认关闭） */
export const getPlanAiStatus = async (): Promise<PlanAiStatusVO> => {
  return await request.get({ url: '/saas/plan/ai/status' })
}

/** 调 A 侧 AI 生成方案草稿（B-1）：A 方案 id / 封面图回填到本方案扩展字段，不写回 A 库 */
export const generatePlanAiDraft = async (id: string): Promise<PlanAiDraftVO> => {
  return await request.post({ url: `/saas/plan/${id}/ai-draft` })
}
