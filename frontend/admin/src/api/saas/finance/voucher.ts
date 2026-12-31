/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface FinanceVoucherVO {
  id: string | number
  voucherNo?: string
  bizType?: number
  amount?: number
  incomeType?: string
  expenseType?: string
  payTime?: string
  remark?: string
  status?: number
}

export interface FinanceVoucherPageReq {
  pageNo: number
  pageSize: number
  bizType?: number
  status?: number
  incomeType?: string
  payTimeBegin?: string
  payTimeEnd?: string
}

/** 财务收支凭证分页（工作台趋势下钻用；需要 saas:finance:voucher:query 权限） */
export const getFinanceVoucherPage = async (params: FinanceVoucherPageReq) => {
  return await request.get({ url: '/saas/finance/voucher/page', params })
}
