/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 材料库 */
export interface MaterialVO {
  id?: string
  name: string
  model?: string
  unit?: string
  category?: string
  spec?: string
  costPrice?: number
  salePrice?: number
  supplierId?: string
  status?: number
}

/** 方案材料明细（材料名/型号/单位是联表补出来的） */
export interface PlanMaterialVO {
  id?: string
  planId?: string
  materialId: string
  materialName?: string
  materialModel?: string
  unit?: string
  spec?: string
  category?: string
  costPrice?: number
  quantity: number
  unitPrice: number
  amount?: number
  remark?: string
}

export interface PlanMaterialSummaryVO {
  planId?: string
  itemCount?: number
  totalQuantity?: number
  totalAmount?: number
  totalCost?: number
}

// ==================== 材料库 ====================

export const getMaterialPage = async (params: any) => {
  return await request.get({ url: '/saas/plan/material/page', params })
}

export const getMaterial = async (id: string) => {
  return await request.get({ url: '/saas/plan/material/get?id=' + id })
}

export const createMaterial = async (data: MaterialVO) => {
  return await request.post({ url: '/saas/plan/material/create', data })
}

export const updateMaterial = async (data: MaterialVO) => {
  return await request.put({ url: '/saas/plan/material/update', data })
}

export const deleteMaterial = async (id: string) => {
  return await request.delete({ url: '/saas/plan/material/delete?id=' + id })
}

// ==================== 方案材料 ====================

export const getPlanMaterialList = async (planId: string) => {
  return await request.get({ url: '/saas/plan/material/list-by-plan?planId=' + planId })
}

/** 整单覆盖保存：先清空该方案的材料行，再按传入清单插入；金额由后端算 */
export const savePlanMaterial = async (data: {
  planId: string
  items: Array<{ materialId: string; quantity: number; unitPrice?: number; remark?: string }>
}) => {
  return await request.post({ url: '/saas/plan/material/save-by-plan', data })
}

/** 方案材料小计：材料金额不进 plan_main.final_amount，单独取 */
export const getPlanMaterialSummary = async (planId: string) => {
  return await request.get({ url: '/saas/plan/material/summary?planId=' + planId })
}
