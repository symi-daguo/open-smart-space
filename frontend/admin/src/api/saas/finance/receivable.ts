/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 应收节点台账 VO */
export interface ReceivablePlanVO {
  id: string | number
  deptId?: string | number
  customerId?: string | number
  projectId?: string | number
  contractId?: string | number
  stage?: string
  planName?: string
  amount?: number | string
  receivedAmount?: number | string
  dueDate?: string
  receiveTime?: string
  status?: number
  remark?: string
  outstanding?: number | string
  overdue?: boolean
  overdueDays?: number
  agingBucket?: string
  createTime?: string
}

/** 分页查询参数 */
export interface ReceivablePlanPageReq {
  pageNo: number
  pageSize: number
  projectId?: string | number
  customerId?: string | number
  status?: number
  stage?: string
  keyword?: string
  overdueOnly?: boolean
}

/** 账龄桶汇总项 */
export interface ReceivableAgingBucket {
  bucket: string
  amount: number | string
  count: number
}

/** 汇总 VO */
export interface ReceivablePlanSummary {
  totalAmount: number | string
  receivedAmount: number | string
  outstandingAmount: number | string
  overdueAmount: number | string
  overdueCount: number
  aging: ReceivableAgingBucket[]
}

/** 新增 / 修改入参 */
export interface ReceivablePlanSaveReq {
  id?: string | number
  planName: string
  stage?: string
  amount: number | string
  customerId?: string | number
  projectId?: string | number
  contractId?: string | number
  dueDate?: string
  remark?: string
}

/** 收款登记入参 */
export interface ReceivableReceiveReq {
  id: string | number
  amount: number | string
  receiveTime?: string
  remark?: string
}

/** 应收台账分页（fms:receivable:query） */
export const getReceivablePlanPage = async (params: ReceivablePlanPageReq) => {
  return await request.get({ url: '/saas/finance/receivable/page', params })
}

/** 应收汇总 + 账龄分布（fms:receivable:query） */
export const getReceivableSummary = async (params: {
  projectId?: string | number
  customerId?: string | number
}) => {
  return await request.get({ url: '/saas/finance/receivable/summary', params })
}

/** 应收节点详情（fms:receivable:query） */
export const getReceivablePlan = async (id: string | number) => {
  return await request.get({ url: '/saas/finance/receivable/get', params: { id } })
}

/** 新建应收节点（fms:receivable:create） */
export const createReceivablePlan = async (data: ReceivablePlanSaveReq) => {
  return await request.post({ url: '/saas/finance/receivable/create', data })
}

/** 修改应收节点（fms:receivable:update） */
export const updateReceivablePlan = async (data: ReceivablePlanSaveReq) => {
  return await request.put({ url: '/saas/finance/receivable/update', data })
}

/** 收款登记（fms:receivable:receive） */
export const registerReceivableReceive = async (data: ReceivableReceiveReq) => {
  return await request.post({ url: '/saas/finance/receivable/receive', data })
}

/** 作废应收节点（fms:receivable:cancel） */
export const cancelReceivablePlan = async (id: string | number) => {
  return await request.post({ url: '/saas/finance/receivable/cancel?id=' + id })
}

/** 删除应收节点（fms:receivable:delete） */
export const deleteReceivablePlan = async (id: string | number) => {
  return await request.delete({ url: '/saas/finance/receivable/delete?id=' + id })
}
