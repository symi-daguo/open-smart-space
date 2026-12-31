/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export const getRuleList = (params?: any) =>
  request.get({ url: '/saas/finance/commission/rule/list', params })

export const saveRule = (data: any) =>
  request.post({ url: '/saas/finance/commission/rule/save', data })

export const deleteRule = (id: string) =>
  request.delete({ url: '/saas/finance/commission/rule/delete', params: { id } })

export const previewCommission = (params: any) =>
  request.get({ url: '/saas/finance/commission/preview', params })

export const createSettlement = (data: any) =>
  request.post({ url: '/saas/finance/commission/settlement/create', data })

export const getSettlementPage = (params: any) =>
  request.get({ url: '/saas/finance/commission/settlement/page', params })

export const getSettlement = (id: string) =>
  request.get({ url: '/saas/finance/commission/settlement/get', params: { id } })

export const confirmSettlement = (id: string) =>
  request.put({ url: '/saas/finance/commission/settlement/confirm', params: { id } })

export const deleteSettlement = (id: string) =>
  request.delete({ url: '/saas/finance/commission/settlement/delete', params: { id } })

export const getOcrPage = (params: any) =>
  request.get({ url: '/saas/finance/ocr/page', params })

export const recognizeOcr = (data: any) =>
  request.post({ url: '/saas/finance/ocr/recognize', data })

export const updateOcr = (data: any) =>
  request.put({ url: '/saas/finance/ocr/update', data })

export const confirmOcr = (id: string, data?: any) =>
  request.post({ url: '/saas/finance/ocr/confirm', params: { id }, data: data || {} })
