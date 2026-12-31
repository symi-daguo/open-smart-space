/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/**
 * 看板 KPI
 *
 * 同一个 KPI 结构在「全局总览」和「单项目」两种场景下用，字段是按场景各自填的，
 * 用不到的那几个是 null。所以这里的字段全部可选，页面按需读。
 */
export interface DashboardKpi {
  /** 项目数（仅总览） */
  projectCount?: number
  /** 空间数 */
  spaceCount?: number
  /** 没挂任何 HA 实例的空间数（仅单项目） */
  spaceWithoutInstance?: number
  /** HA 实例总数 */
  instanceCount?: number
  /** 在线实例数（status = 1） */
  instanceOnline?: number
  /** 设备总数 */
  deviceCount?: number
  /** 在线设备数（available = true） */
  deviceOnline?: number
  /** 在线率，百分比，保留 1 位小数；总数 0 时是 0 */
  deviceOnlineRate?: number
  /** 未关联产品库的设备数 */
  unboundDeviceCount?: number
}

/** 一个项目的统计行 */
export interface ProjectStat {
  projectId: number
  projectName: string
  instanceCount: number
  instanceOnline: number
  deviceCount: number
  deviceOnline: number
  spaceCount: number
}

/** 一个空间节点的统计行（deviceCount / deviceOnline 含下级空间） */
export interface SpaceStat {
  spaceId: number
  spaceName: string
  /** 1 城市 2 楼栋 3 楼层 4 房间 9 其他 */
  spaceType: number
  /** 层级，从 1 开始，页面按它缩进 */
  level: number
  /** 直接挂在这个空间上的实例数 */
  instanceCount: number
  deviceCount: number
  deviceOnline: number
}

/** 一个设备域的统计 */
export interface DomainStat {
  domain: string
  count: number
  onlineCount: number
}

/** 异常实例提醒（status != 1） */
export interface InstanceWarning {
  instanceId: number
  name: string
  /** 0 未连接 1 在线 2 离线 3 异常 */
  status: number
  lastError?: string
  lastHeartbeat?: string
}

/** 离线设备提醒（available = false） */
export interface DeviceWarning {
  deviceId: number
  entityId: string
  friendlyName?: string
  domain?: string
  instanceName?: string
  state?: string
  lastSyncTime?: string
}

/** 全局总览 */
export interface DashboardOverviewVO {
  kpi: DashboardKpi
  projectStats: ProjectStat[]
  domainStats: DomainStat[]
  instanceWarnings: InstanceWarning[]
}

/** 单项目看板里的项目信息；为 null 表示项目不存在或无权访问 */
export interface DashboardProjectBrief {
  id: number
  name: string
  projectNo?: string
  address?: string
  /** 1 待开工 2 施工中 3 已完成 4 已作废 */
  status?: number
}

/** 单项目看板 */
export interface DashboardProjectVO {
  project: DashboardProjectBrief | null
  kpi: DashboardKpi
  spaceStats: SpaceStat[]
  domainStats: DomainStat[]
  deviceWarnings: DeviceWarning[]
}

/** 趋势的一个点 */
export interface TrendPoint {
  /** yyyy-MM-dd */
  statDate: string
  newDeviceCount: number
  totalDeviceCount: number
}

/**
 * 趋势
 *
 * 只有「每日新增 + 累计总量」是真实数据；历史在线率没有快照表，
 * 后端不返回，前端也不要画那条线。
 */
export interface DashboardTrendVO {
  days: number
  points: TrendPoint[]
  currentDeviceCount: number
  currentOnlineDeviceCount: number
  currentOnlineRate: number
  /** 口径说明，直接展示给用户 */
  note: string
}

/** 空间类型 */
export const SPACE_TYPES: Record<number, string> = {
  1: '城市',
  2: '楼栋',
  3: '楼层',
  4: '房间',
  9: '其他'
}

export const spaceTypeLabel = (type?: number) => SPACE_TYPES[type ?? 9] || '其他'

// ============ 接口 ============

/** 全局总览：一次拿齐 KPI / 项目柱图 / 类型环图 / 实例告警 */
export const getDashboardOverview = async (): Promise<DashboardOverviewVO> => {
  return await request.get({ url: '/saas/iot/dashboard/overview' })
}

/** 单项目看板；project 为 null 表示项目不存在或无权访问 */
export const getProjectDashboard = async (projectId: number): Promise<DashboardProjectVO> => {
  return await request.get({ url: '/saas/iot/dashboard/project?projectId=' + projectId })
}

/** 近 N 天设备增长趋势，days 取值 1~90，默认 7 */
export const getDashboardTrend = async (days = 7): Promise<DashboardTrendVO> => {
  return await request.get({ url: '/saas/iot/dashboard/trend?days=' + days })
}
