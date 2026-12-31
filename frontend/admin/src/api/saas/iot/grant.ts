/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** 实例授权（一台 HA × 一个账号 一条记录） */
export interface GrantVO {
  id?: number
  instanceId?: number
  instanceName?: string
  projectId?: number
  projectName?: string
  userId?: number
  userName?: string
  userNickname?: string
  /** 1 查看 / 2 控制 / 3 管理 */
  grantLevel?: number
  grantLevelName?: string
  expireTime?: string
  /** 后端算好的过期标记，前端不要自己再拿当前时间比 */
  expired?: boolean
  remark?: string
  createTime?: string
}

/** 新增 / 修改提交体 */
export interface GrantSaveReq {
  id?: number
  instanceId?: number
  userId?: number
  grantLevel: number
  /** 空表示长期有效 */
  expireTime?: string
  remark?: string
}

/** 批量授权：instanceIds 与 projectId 二选一，userIds 必填 */
export interface GrantBatchReq {
  instanceIds?: number[]
  projectId?: number
  userIds: number[]
  grantLevel: number
  expireTime?: string
  remark?: string
}

/** 当前登录人对某实例的权限探测结果 */
export interface GrantCheckVO {
  instanceId: number
  grantLevel?: number
  canView: boolean
  canControl: boolean
  canManage: boolean
  /** true 表示超管，不受授权表限制 */
  unrestricted: boolean
}

// ============ 常量 ============

/** 三级权限：数字越大权限越大，且是包含关系（管理 ⊃ 控制 ⊃ 查看） */
export const GRANT_LEVEL = {
  1: {
    label: '查看',
    type: 'info' as const,
    desc: '看设备列表、看板和实时状态，不能操作'
  },
  2: {
    label: '控制',
    type: 'warning' as const,
    desc: '在查看基础上，可开关设备、下发场景'
  },
  3: {
    label: '管理',
    type: 'danger' as const,
    desc: '在控制基础上，可同步设备、改实例配置、生成 frp'
  }
}

export const levelOf = (level?: number) =>
  GRANT_LEVEL[(level ?? 1) as keyof typeof GRANT_LEVEL] || GRANT_LEVEL[1]

// ============ 授权 CRUD ============

export const getGrantPage = async (params: any) => {
  return await request.get({ url: '/saas/iot/grant/page', params })
}

/** 某台实例上的全部授权（实例详情页用） */
export const getGrantListByInstance = async (instanceId: number): Promise<GrantVO[]> => {
  return await request.get({ url: '/saas/iot/grant/list-by-instance', params: { instanceId } })
}

/** 某个账号的全部授权（账号详情用） */
export const getGrantListByUser = async (userId: number): Promise<GrantVO[]> => {
  return await request.get({ url: '/saas/iot/grant/list-by-user', params: { userId } })
}

export const createGrant = async (data: GrantSaveReq) => {
  return await request.post({ url: '/saas/iot/grant/create', data })
}

/** 只改级别 / 到期 / 备注；换实例或换账号请删了重建 */
export const updateGrant = async (data: GrantSaveReq) => {
  return await request.put({ url: '/saas/iot/grant/update', data })
}

export const deleteGrant = async (id: number) => {
  return await request.delete({ url: '/saas/iot/grant/delete?id=' + id })
}

/** 返回实际写入的条数（已存在的授权按更新处理） */
export const batchGrant = async (data: GrantBatchReq): Promise<number> => {
  return await request.post({ url: '/saas/iot/grant/batch', data })
}

/** 探测当前登录人对该实例的权限，用于决定顶部是否提示「你是超管」 */
export const checkGrant = async (instanceId: number): Promise<GrantCheckVO> => {
  return await request.get({ url: '/saas/iot/grant/check', params: { instanceId } })
}
