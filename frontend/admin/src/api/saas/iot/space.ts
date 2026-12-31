/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/** 空间节点（扁平列表 / 树节点共用；树节点多一个 children） */
export interface SpaceVO {
  id?: number
  projectId: number
  parentId?: number
  name: string
  /** 1 城市 2 楼栋 3 楼层 4 房间 9 其他 */
  spaceType: number
  spaceTypeName?: string
  /** 物化路径 /1/5/12/，后端维护，前端只读 */
  path?: string
  level?: number
  sort?: number
  /** 直属该空间的 HA 实例数 */
  instanceCount?: number
  /** 直属该空间实例下的设备数 */
  deviceCount?: number
  remark?: string
  createTime?: string
  children?: SpaceVO[]
}

/** 空间下挂的 HA 实例（后端返回原生行，这里只声明会用到的字段） */
export interface SpaceInstanceVO {
  id: number
  name: string
  spaceId?: number
  spaceName?: string
  baseUrl?: string
  /** 0 未连接 1 在线 2 离线 3 异常 */
  status?: number
  version?: string
  location?: string
  lastError?: string
}

export interface SpaceBindReq {
  instanceId: number
  projectId: number
  /** 留空 = 挂在项目级，整店一个 HA 管全场 */
  spaceId?: number
}

export interface ProjectOverviewVO {
  projectId: number
  spaceCount: number
  cityCount: number
  buildingCount: number
  floorCount: number
  roomCount: number
  otherCount: number
  instanceCount: number
  onlineInstanceCount: number
  deviceCount: number
  onlineDeviceCount: number
  /** 没有任何实例覆盖的房间数 */
  uncoveredRoomCount: number
  /** 项目级实例数（space_id 为空） */
  projectLevelInstanceCount: number
}

// ============ 常量 ============

export const SPACE_TYPE = {
  1: { label: '城市', color: '#409eff' },
  2: { label: '楼栋', color: '#67c23a' },
  3: { label: '楼层', color: '#e6a23c' },
  4: { label: '房间', color: '#909399' },
  9: { label: '其他', color: '#b1b3b8' }
} as const

export const spaceTypeLabel = (type?: number) =>
  SPACE_TYPE[(type ?? 9) as keyof typeof SPACE_TYPE]?.label || '其他'

/** 树的层级上限，和后端 SpaceServiceImpl.MAX_LEVEL 保持一致（仅用于提示） */
export const MAX_SPACE_LEVEL = 5

// ============ 空间 CRUD ============

/** 整棵树（不分页）：空间是配置数据，一个项目几十个节点，分页反而拼不起来 */
export const getSpaceTree = async (projectId: number) => {
  return await request.get({ url: '/saas/iot/space/tree', params: { projectId } })
}

/** 扁平列表，带 path / level / parentId */
export const getSpaceList = async (projectId: number) => {
  return await request.get({ url: '/saas/iot/space/list', params: { projectId } })
}

export const getSpace = async (id: number) => {
  return await request.get({ url: '/saas/iot/space/get?id=' + id })
}

export const createSpace = async (data: SpaceVO) => {
  return await request.post({ url: '/saas/iot/space/create', data })
}

export const updateSpace = async (data: SpaceVO) => {
  // path / level 是后端派生字段，传了也会被忽略；这里只提交用户可改的字段
  return await request.put({ url: '/saas/iot/space/update', data })
}

export const deleteSpace = async (id: number) => {
  return await request.delete({ url: '/saas/iot/space/delete?id=' + id })
}

// ============ 实例归属 ============

/** 把实例挂到项目或空间（spaceId 为空 = 项目级） */
export const bindSpaceInstance = async (data: SpaceBindReq) => {
  return await request.put({ url: '/saas/iot/space/bind-instance', data })
}

/** 空间（含子孙）下挂的实例；只传 projectId 时返回项目全部实例（含项目级） */
export const getSpaceInstances = async (params: { spaceId?: number; projectId?: number }) => {
  return await request.get({ url: '/saas/iot/space/instances', params })
}

/** 每个空间挂了几台实例、几台设备（含子孙） */
export const getSpaceInstanceSummary = async (projectId: number) => {
  return await request.get({ url: '/saas/iot/space/instance-summary', params: { projectId } })
}

// ============ 项目概览 ============

export const getSpaceProjectOverview = async (projectId: number) => {
  return await request.get({ url: '/saas/iot/space/project-overview', params: { projectId } })
}
