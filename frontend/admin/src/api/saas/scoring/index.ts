/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface ScoringEventVO {
  id?: number
  name: string
  description?: string
  scoreSeconds?: number
  remark?: string
}

export interface ScoringSessionVO {
  id?: number
  eventId: number
  scheduleId?: number
  teacherId: number
  sessionNo?: number
  remark?: string
}

export const getEventList = async () => request.get({ url: '/saas/scoring/event/list' })
export const createEvent = async (data: ScoringEventVO) => request.post({ url: '/saas/scoring/event/create', data })
export const updateEvent = async (data: ScoringEventVO) => request.put({ url: '/saas/scoring/event/update', data })
export const deleteEvent = async (id: number) => request.delete({ url: '/saas/scoring/event/delete?id=' + id })
export const startEvent = async (id: number) => request.put({ url: '/saas/scoring/event/start?id=' + id })

export const getSessionList = async (eventId: number) =>
  request.get({ url: '/saas/scoring/session/list?eventId=' + eventId })
export const createSession = async (data: ScoringSessionVO) =>
  request.post({ url: '/saas/scoring/session/create', data })
export const updateSession = async (data: ScoringSessionVO) =>
  request.put({ url: '/saas/scoring/session/update', data })
export const deleteSession = async (id: number) => request.delete({ url: '/saas/scoring/session/delete?id=' + id })
/** 开启打分窗口（默认 120 秒） */
export const openScoring = async (id: number) => request.put({ url: '/saas/scoring/session/open?id=' + id })
/** 提前关闭打分 */
export const closeScoring = async (id: number) => request.put({ url: '/saas/scoring/session/close?id=' + id })

export const getScoreList = async (sessionId: number) =>
  request.get({ url: '/saas/scoring/score/list?sessionId=' + sessionId })
/** 作废一条打分（机械清洗之外的例外，必须写原因） */
export const invalidateScore = async (id: number, reason: string) =>
  request.put({ url: `/saas/scoring/score/invalidate?id=${id}&reason=${encodeURIComponent(reason)}` })

export const drawWinner = async (sessionId: number, prizeName?: string) =>
  request.post({
    url: `/saas/scoring/draw?sessionId=${sessionId}${prizeName ? '&prizeName=' + encodeURIComponent(prizeName) : ''}`
  })
export const confirmDraw = async (id: number, arrived: boolean, remark?: string) =>
  request.put({
    url: `/saas/scoring/draw/confirm?id=${id}&arrived=${arrived}${remark ? '&remark=' + encodeURIComponent(remark) : ''}`
  })
export const getDrawList = async (sessionId: number) =>
  request.get({ url: '/saas/scoring/draw/list?sessionId=' + sessionId })

/** 结算并生成榜单（可重复执行，会覆盖上次结果） */
export const settleEvent = async (eventId: number) =>
  request.post({ url: '/saas/scoring/settle?eventId=' + eventId })
export const getResultList = async (eventId: number) =>
  request.get({ url: '/saas/scoring/result/list?eventId=' + eventId })
