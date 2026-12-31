/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 方案一键下单 / 现场文件下发 的接口封装
 *
 * 单独一个文件而不是往 api/saas/plan/index.ts 里加：
 * 那个文件是方案编辑页的契约，正在被另一路改动同时编辑，
 * 两边都往里追加会在合并时互相踩。这里的接口也只服务于这两个新页面。
 */

/** 方案下拉选项（复用方案分页，取 id / planNo / name / customerName / status） */
export interface PlanOption {
  id: string
  planNo?: string
  name: string
  customerName?: string
  status?: number
}

export interface ConvertItem {
  itemId: string
  productId: string
  productName?: string
  productModel?: string
  unit?: string
  pointType?: string
  quantity: number
  finalPrice?: number
  amount?: number
  isGift?: boolean
  remark?: string
  stockQty?: number
  gapQty?: number
  shortage?: boolean
}

export interface ConvertRoom {
  roomId?: string
  roomName: string
  items: ConvertItem[]
}

export interface ConvertPreview {
  planId: string
  planNo?: string
  planName?: string
  customerId?: string
  customerName?: string
  status?: number
  statusLabel?: string
  convertible?: boolean
  blockReason?: string
  finalAmount?: number
  saleOrderId?: string
  saleOrderNo?: string
  projectOutId?: string
  projectOutNo?: string
  projectId?: string
  projectName?: string
  totalItems?: number
  totalQty?: number
  shortageCount?: number
  rooms?: ConvertRoom[]
}

export interface ConvertResult {
  orderType: string
  orderLabel: string
  orderId: string
  orderNo?: string
  itemCount?: number
  totalQty?: number
  totalAmount?: number
  planNo?: string
}

export interface ProjectOption {
  id: string
  projectNo?: string
  name: string
  status?: number
}

export interface ExportSummary {
  planId: string
  planNo?: string
  planName?: string
  customerName?: string
  itemCount?: number
  roomCount?: number
  productCount?: number
  entityFieldAvailable?: boolean
}

/** 方案下拉（远程搜索） */
export const getPlanOptions = async (params: any) => {
  return await request.get({ url: '/saas/plan/page', params })
}

/** 下单预览：方案头 + 按房间分组的点位 + 库存缺口 */
export const getConvertPreview = async (planId: string, warehouseId?: string) => {
  return await request.get({ url: '/saas/plan/convert/preview', params: { planId, warehouseId } })
}

/** 缺货预警：按产品的需求 / 库存 / 缺口 */
export const getStockCheck = async (planId: string, warehouseId?: string) => {
  return await request.get({ url: '/saas/plan/convert/stock-check', params: { planId, warehouseId } })
}

/** 项目出货单的项目候选 */
export const getProjectCandidates = async (planId: string) => {
  return await request.get({ url: '/saas/plan/convert/project-candidates', params: { planId } })
}

/** 生成销售单（后端幂等，连点只会成功一次） */
export const convertToSaleOrder = async (data: any) => {
  return await request.post({ url: '/saas/plan/convert/sale-order', data })
}

/** 生成项目出货单 */
export const convertToProjectOut = async (data: any) => {
  return await request.post({ url: '/saas/plan/convert/project-out', data })
}

/** 导出统计（三个卡片上的条数） */
export const getExportSummary = async (planId: string) => {
  return await request.get({ url: '/saas/plan/export/summary', params: { planId } })
}

/** 设备点位表（csv / json） */
export const exportDeviceList = async (planId: string, format: 'csv' | 'json' = 'csv') => {
  return await request.download({ url: '/saas/plan/export/device-list', params: { planId, format } })
}

/** 调试清单（csv / json） */
export const exportCommissioning = async (planId: string, format: 'csv' | 'json' = 'csv') => {
  return await request.download({ url: '/saas/plan/export/commissioning', params: { planId, format } })
}

/** HA 配置片段（yaml 纯文本） */
export const exportHaConfig = async (planId: string) => {
  return await request.download({ url: '/saas/plan/export/ha-config', params: { planId } })
}
