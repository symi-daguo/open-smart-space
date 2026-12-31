/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** 组织树节点（GET /saas/system/dept/tree） */
export interface DeptTreeVO {
  id: number
  name: string
  /** 0 表示顶层 */
  parentId: number
  sort?: number
  leaderUserId?: number
  /** 负责人姓名，后端拼好，前端不用再反查 */
  leaderName?: string
  phone?: string
  email?: string
  /** 0 启用 1 停用 */
  status?: number
  /** 本部门直属员工数 */
  userCount?: number
  /** 直属下级部门数 */
  childCount?: number
  children?: DeptTreeVO[]
}

/** 顶部指标 + 当前登录人的数据范围（GET /saas/system/dept/overview） */
export interface DeptOverviewVO {
  deptCount: number
  userCount: number
  /** 没挂部门的员工数：这些人当前的查询不受部门收束，必须显式提示 */
  unassignedUserCount: number
  /** 1 全部 2 本部门及下级 3 仅本人 */
  dataScope: number
  dataScopeLabel: string
  deptId?: number
}

/** 部门详情（GET /saas/system/dept/get） */
export interface DeptDetailVO {
  id: number
  name: string
  parentId: number
  parentName?: string
  /** 从根到自身的名称路径，用于面包屑 */
  ancestorPath?: string[]
  sort?: number
  leaderUserId?: number
  leaderName?: string
  phone?: string
  email?: string
  status?: number
  userCount?: number
  childCount?: number
  descendantCount?: number
  /** 关联业务数据条数，>0 时不允许删除 */
  businessRefCount?: number
  createTime?: string
}

/** 部门下的员工（只读） */
export interface DeptUserVO {
  id: number
  username?: string
  nickname?: string
  mobile?: string
  status?: number
  createTime?: string
}

export interface DeptSaveVO {
  id?: number
  name: string
  parentId?: number
  sort?: number
  leaderUserId?: number
  phone?: string
  email?: string
  status?: number
}

// ============ 接口 ============

export const getDeptTree = async () => {
  return await request.get({ url: '/saas/system/dept/tree' })
}

export const getDeptOverview = async () => {
  return await request.get({ url: '/saas/system/dept/overview' })
}

export const getDeptDetail = async (id: number) => {
  return await request.get({ url: '/saas/system/dept/get', params: { id } })
}

export const getDeptDescendantIds = async (id: number) => {
  return await request.get({ url: '/saas/system/dept/descendant-ids', params: { id } })
}

export const getDeptAncestorPath = async (id: number) => {
  return await request.get({ url: '/saas/system/dept/ancestor-path', params: { id } })
}

export const getDeptUsers = async (id: number) => {
  return await request.get({ url: '/saas/system/dept/users', params: { id } })
}

export const createDept = async (data: DeptSaveVO) => {
  return await request.post({ url: '/saas/system/dept/create', data })
}

export const updateDept = async (data: DeptSaveVO) => {
  return await request.put({ url: '/saas/system/dept/update', data })
}

export const deleteDept = async (id: number) => {
  return await request.delete({ url: '/saas/system/dept/delete', params: { id } })
}

/** 调整上级：parentId 传 0 表示移到顶层 */
export const moveDept = async (id: number, parentId: number) => {
  return await request.put({ url: '/saas/system/dept/move', params: { id, parentId } })
}
