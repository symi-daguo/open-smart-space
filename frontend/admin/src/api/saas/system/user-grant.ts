/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** 员工下拉项（GET /saas/system/user-grant/user-options） */
export interface UserOptionVO {
  id: string | number
  username: string
  nickname?: string
  mobile?: string
  /** 0 启用 1 停用 */
  status?: number
}

/** 一条个体授权（GET /saas/system/user-grant/list） */
export interface UserGrantVO {
  id: number
  userId: number
  menuId: number
  menuName?: string
  permission?: string
  /** 1 额外授予 2 显式拒绝 */
  grantType: number
  expireTime?: string
  /** 已过期：行还在，但不再参与权限计算 */
  expired?: boolean
  reason?: string
  creator?: string
  createTime?: string
}

/** 可授予权限树节点（GET /saas/system/user-grant/candidates） */
export interface GrantCandidateVO {
  id: number
  name: string
  permission?: string
  /** 1 目录 2 菜单 3 按钮 */
  type: number
  /** 角色已经带来了这个权限 */
  fromRole?: boolean
  roleNames?: string
  /** 已配置的个体授权类型，空表示没配 */
  grantType?: number
  children?: GrantCandidateVO[]
}

/** 最终生效权限（GET /saas/system/user-grant/effective） */
export interface EffectiveItemVO {
  permission: string
  menuName?: string
  roleNames?: string
}

export interface EffectivePermissionVO {
  userId: number
  /** 超管无视显式拒绝 */
  superAdmin?: boolean
  effective: string[]
  fromRole: EffectiveItemVO[]
  granted: EffectiveItemVO[]
  denied: EffectiveItemVO[]
  /** 角色给了、但被显式拒绝掉的权限串 */
  removedByDeny: string[]
}

/** 批量授予请求（POST /saas/system/user-grant/grant） */
export interface GrantSaveVO {
  userId: number
  menuIds: number[]
  grantType: number
  expireTime?: string
  /** 必填，审计用 */
  reason: string
}

// ============ 接口 ============

export const getUserOptions = async (keyword?: string) => {
  return await request.get({ url: '/saas/system/user-grant/user-options', params: { keyword } })
}

export const getUserGrantList = async (userId: string | number) => {
  return await request.get({ url: '/saas/system/user-grant/list', params: { userId } })
}

export const getGrantCandidates = async (userId: string | number) => {
  return await request.get({ url: '/saas/system/user-grant/candidates', params: { userId } })
}

export const grantUserPermission = async (data: GrantSaveVO) => {
  return await request.post({ url: '/saas/system/user-grant/grant', data })
}

export const revokeUserGrant = async (userId: string | number, menuId: string | number) => {
  return await request.delete({
    url: '/saas/system/user-grant/revoke',
    params: { userId, menuId }
  })
}

export const getEffectivePermissions = async (userId: string | number) => {
  return await request.get({ url: '/saas/system/user-grant/effective', params: { userId } })
}
