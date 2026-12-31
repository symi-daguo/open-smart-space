/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

/** 变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他 */
export const CHANGE_ORDER_TYPE: Record<string, { label: string; type: TagType }> = {
  add: { label: '增项', type: 'success' },
  reduce: { label: '减项', type: 'warning' },
  brand: { label: '换品牌', type: 'primary' },
  other: { label: '其他', type: 'info' }
}

/** 状态：1 草稿 2 待客户确认 3 已确认 4 已拒绝 5 已取消 */
export const CHANGE_ORDER_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '草稿', type: 'info' },
  2: { label: '待客户确认', type: 'warning' },
  3: { label: '已确认', type: 'success' },
  4: { label: '已拒绝', type: 'danger' },
  5: { label: '已取消', type: 'info' }
}

export interface ChangeOrderItemVO {
  name?: string
  oldModel?: string
  newModel?: string
  qty?: number | string
  amount?: number | string
  remark?: string
}

export interface ChangeOrderVO {
  id: number
  changeNo?: string
  projectId: number | string
  projectName?: string
  title: string
  changeType?: string
  changeTypeLabel?: string
  amount?: number | string
  description?: string
  items?: ChangeOrderItemVO[]
  status: number
  statusLabel?: string
  confirmRemark?: string
  confirmTime?: string
  createTime?: string
}

export const getChangeOrderPage = async (params: any) =>
  await request.get({ url: '/saas/project/change-order/page', params })

export const getChangeOrder = async (id: number | string): Promise<ChangeOrderVO> =>
  await request.get({ url: '/saas/project/change-order/get', params: { id } })

export const createChangeOrder = async (data: Partial<ChangeOrderVO>) =>
  await request.post({ url: '/saas/project/change-order/create', data })

export const updateChangeOrder = async (data: Partial<ChangeOrderVO>) =>
  await request.put({ url: '/saas/project/change-order/update', data })

export const submitChangeOrder = async (id: number | string) =>
  await request.post({ url: '/saas/project/change-order/submit', params: { id } })

export const confirmChangeOrder = async (data: { id: number | string; confirmRemark?: string }) =>
  await request.post({ url: '/saas/project/change-order/confirm', data })

export const rejectChangeOrder = async (data: { id: number | string; confirmRemark?: string }) =>
  await request.post({ url: '/saas/project/change-order/reject', data })

export const cancelChangeOrder = async (id: number | string) =>
  await request.post({ url: '/saas/project/change-order/cancel', params: { id } })

export const deleteChangeOrder = async (id: number | string) =>
  await request.delete({ url: '/saas/project/change-order/delete', params: { id } })
