/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 售后工单状态
 *
 * 0 已取消 / 1 待派单 / 2 待接收 / 3 服务中 / 4 已完成 / 5 已关单
 * 颜色语义：待派单红（没人管最危险）→ 待接收橙 → 服务中蓝 → 已完成绿 → 关单灰
 */
export const AFTERSALE_STATUS = {
  0: { label: '已取消', type: 'info' as const },
  1: { label: '待派单', type: 'danger' as const },
  2: { label: '待接收', type: 'warning' as const },
  3: { label: '服务中', type: 'primary' as const },
  4: { label: '已完成', type: 'success' as const },
  5: { label: '已关单', type: 'info' as const }
}

/** 流转日志动作：时间轴的每一条 */
export const AFTERSALE_ACTION: Record<string, { label: string; color: string }> = {
  create: { label: '创建工单', color: '#8a8a9e' },
  assign: { label: '派单', color: '#2157ac' },
  accept: { label: '接单', color: '#0ea5e9' },
  arrive: { label: '到达现场', color: '#f59e0b' },
  finish: { label: '服务完成', color: '#10b981' },
  close: { label: '关单', color: '#64748b' },
  reject: { label: '退回', color: '#ef4444' },
  cancel: { label: '取消', color: '#94a3b8' },
  // 整单删除留痕：删除后工单本身没了，日志是唯一还能回答「谁删的」的地方
  delete: { label: '删除工单', color: '#b91c1c' }
}

/** 来源：报修单从哪来的 */
export const AFTERSALE_SOURCE = {
  1: { label: '客户报修' },
  2: { label: '内部创建' },
  3: { label: '项目转售后' }
}

/** 紧急程度 */
export const AFTERSALE_URGENCY = {
  1: { label: '普通', type: 'info' as const },
  2: { label: '紧急', type: 'danger' as const }
}

export interface AftersaleVO {
  id?: number
  ticketNo?: string
  customerId?: number
  customerName?: string
  /** 客户已被删除：名字仍会返回（历史留痕），界面要标注 */
  customerDeleted?: boolean
  projectId?: number
  contactName?: string
  contactPhone?: string
  address?: string
  typeId?: number
  typeName?: string
  problemDesc?: string
  images?: string[]
  status?: number
  urgency?: number
  assignUserId?: number
  assignUserName?: string
  assignTime?: string
  acceptTime?: string
  arriveTime?: string
  finishTime?: string
  closeTime?: string
  solutionId?: number
  solutionName?: string
  solutionDesc?: string
  costAmount?: number
  feeAmount?: number
  isFree?: boolean
  source?: number
  remark?: string
  createTime?: string
  updateTime?: string
}

export interface AftersaleLogVO {
  id: number
  ticketId: number
  action: string
  fromStatus?: number
  toStatus?: number
  operatorId?: number
  operatorName?: string
  remark?: string
  createTime: string
}

export interface AftersaleConfigVO {
  id?: number
  name: string
  sort?: number
  status?: number
  createTime?: string
}

export interface AftersaleStatVO {
  pending: number
  accepted: number
  inService: number
  finished: number
  total: number
  todayNew: number
}

// ==================== 工单 ====================

export const getAftersalePage = async (params: any) => {
  return await request.get({ url: '/saas/aftersale/page', params })
}

export const getAftersale = async (id: number) => {
  return await request.get({ url: '/saas/aftersale/get?id=' + id })
}

export const createAftersale = async (data: AftersaleVO) => {
  return await request.post({ url: '/saas/aftersale/create', data })
}

export const updateAftersale = async (data: AftersaleVO) => {
  return await request.put({ url: '/saas/aftersale/update', data })
}

export const deleteAftersale = async (id: number) => {
  return await request.delete({ url: '/saas/aftersale/delete?id=' + id })
}

export const getAftersaleLog = async (ticketId: number) => {
  return await request.get({ url: '/saas/aftersale/log?ticketId=' + ticketId })
}

export const getAftersaleStat = async () => {
  return await request.get({ url: '/saas/aftersale/stat' })
}

// 状态流转：合法性全部由后端状态机判定，前端只负责把不该点的按钮藏起来
export const assignAftersale = async (data: { id: number; assignUserId: number }) => {
  return await request.post({ url: '/saas/aftersale/assign', data })
}

export const acceptAftersale = async (id: number) => {
  return await request.post({ url: '/saas/aftersale/accept', data: { id } })
}

export const arriveAftersale = async (id: number) => {
  return await request.post({ url: '/saas/aftersale/arrive', data: { id } })
}

export const finishAftersale = async (data: {
  id: number
  solutionId: number
  solutionDesc?: string
  costAmount?: number
  feeAmount?: number
}) => {
  return await request.post({ url: '/saas/aftersale/finish', data })
}

export const closeAftersale = async (id: number) => {
  return await request.post({ url: '/saas/aftersale/close', data: { id } })
}

export const rejectAftersale = async (id: number, remark?: string) => {
  return await request.post({ url: '/saas/aftersale/reject', data: { id, remark } })
}

export const cancelAftersale = async (id: number, remark?: string) => {
  return await request.post({ url: '/saas/aftersale/cancel', data: { id, remark } })
}

// ==================== 售后类型 ====================

export const getTypeList = async () => {
  return await request.get({ url: '/saas/aftersale/type/list' })
}

export const createType = async (data: AftersaleConfigVO) => {
  return await request.post({ url: '/saas/aftersale/type/create', data })
}

export const updateType = async (data: AftersaleConfigVO) => {
  return await request.put({ url: '/saas/aftersale/type/update', data })
}

export const deleteType = async (id: number) => {
  return await request.delete({ url: '/saas/aftersale/type/delete?id=' + id })
}

// ==================== 解决方式 ====================

export const getSolutionList = async () => {
  return await request.get({ url: '/saas/aftersale/solution/list' })
}

export const createSolution = async (data: AftersaleConfigVO) => {
  return await request.post({ url: '/saas/aftersale/solution/create', data })
}

export const updateSolution = async (data: AftersaleConfigVO) => {
  return await request.put({ url: '/saas/aftersale/solution/update', data })
}

export const deleteSolution = async (id: number) => {
  return await request.delete({ url: '/saas/aftersale/solution/delete?id=' + id })
}
