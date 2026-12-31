/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 费用计算方式：1 按产品数 2 按金额比例 3 固定 */
export const FEE_MODE: Record<number, { label: string; hint: string }> = {
  1: { label: '按产品数', hint: '每台收固定金额；数值填 0 表示沿用产品档案里的费用' },
  2: { label: '按金额比例', hint: '按产品折后金额的百分比收（填 5 表示 5%）' },
  3: { label: '固定金额', hint: '整单固定收一笔，与产品数量无关' }
}

export interface PlanConfigVO {
  installFeeMode?: number
  installFeeValue?: number
  debugFeeMode?: number
  debugFeeValue?: number
  discountEnabled?: boolean
  showCostToSalesman?: boolean
  minGrossRate?: number | null
  /** true = 该租户还没保存过配置，当前展示的是后端默认值 */
  usingDefault?: boolean
}

export const getPlanConfig = async () => {
  return await request.get({ url: '/saas/plan/config/get' })
}

export const updatePlanConfig = async (data: PlanConfigVO) => {
  return await request.put({ url: '/saas/plan/config/update', data })
}
