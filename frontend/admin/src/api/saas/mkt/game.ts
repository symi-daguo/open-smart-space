/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'
import { getTenantId } from '@/utils/auth'

export interface GameActivityVO {
  id?: number
  name: string
  type?: number
  startDate?: string
  endDate?: string
  signPoints?: number
  streakBonus?: string
  drawCost?: number
  remark?: string
}

export interface GamePrizeVO {
  id?: number
  activityId: number
  name: string
  prizeType?: number
  points?: number
  total?: number
  weight?: number
  /** 图标名，如 mdi:cup（开源可商用） */
  iconName?: string
  iconSvg?: string
  sort?: number
  status?: number
}

export const getActivityList = async () => request.get({ url: '/saas/mkt/game/activity/list' })
export const getActivity = async (id: number) => request.get({ url: '/saas/mkt/game/activity/get?id=' + id })
export const createActivity = async (data: GameActivityVO) =>
  request.post({ url: '/saas/mkt/game/activity/create', data })
export const updateActivity = async (data: GameActivityVO) =>
  request.put({ url: '/saas/mkt/game/activity/update', data })
export const deleteActivity = async (id: number) =>
  request.delete({ url: '/saas/mkt/game/activity/delete?id=' + id })
/** status: 1 进行中 / 2 已结束 */
export const updateActivityStatus = async (id: number, status: number) =>
  request.put({ url: `/saas/mkt/game/activity/status?id=${id}&status=${status}` })

export const getPrizeList = async (activityId: number) =>
  request.get({ url: '/saas/mkt/game/prize/list?activityId=' + activityId })
export const createPrize = async (data: GamePrizeVO) =>
  request.post({ url: '/saas/mkt/game/prize/create', data })
export const updatePrize = async (data: GamePrizeVO) =>
  request.put({ url: '/saas/mkt/game/prize/update', data })
export const deletePrize = async (id: number) => request.delete({ url: '/saas/mkt/game/prize/delete?id=' + id })

export const getDrawList = async (activityId: number, limit = 50) =>
  request.get({ url: `/saas/mkt/game/draw/list?activityId=${activityId}&limit=${limit}` })

/** 公开活动信息（转盘渲染用，不含权重） */
export const getPublicActivity = async (activityId: number) =>
  request.get({ url: '/saas/mkt/game/public/activity?activityId=' + activityId })

/** 签到（H5 匿名） */
export const signIn = async (activityId: number, openid: string, nickname?: string) =>
  request.post({
    url: '/saas/mkt/game/sign',
    data: { tenantId: getTenantId() || 1, activityId, openid, nickname }
  })

/** 抽奖（H5 匿名） */
export const draw = async (activityId: number, openid: string) =>
  request.post({ url: '/saas/mkt/game/draw', data: { tenantId: getTenantId() || 1, activityId, openid } })

export const getMyState = async (activityId: number, openid: string) =>
  request.get({ url: `/saas/mkt/game/my-state?activityId=${activityId}&openid=${openid}` })
