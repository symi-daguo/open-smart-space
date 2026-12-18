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
  rooms?: PlanRoom[]
  items?: PlanItemLine[]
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
