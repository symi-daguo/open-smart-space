/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduScheduleVO {
  id?: number
  classId: number
  lessonDate: string
  startTime: string
  endTime: string
  teacherId?: number
  classroom?: string
  topic?: string
  status: number
  remark?: string
}

export const getSchedulePage = (params: any) =>
  request.get({ url: '/saas/edu-schedule/page', params })
export const getSchedule = (id: number) =>
  request.get({ url: '/saas/edu-schedule/get?id=' + id })
export const getScheduleListByClass = (classId: number) =>
  request.get({ url: '/saas/edu-schedule/list-by-class?classId=' + classId })
export const createSchedule = (data: EduScheduleVO) =>
  request.post({ url: '/saas/edu-schedule/create', data })
export const updateSchedule = (data: EduScheduleVO) =>
  request.put({ url: '/saas/edu-schedule/update', data })
export const deleteSchedule = (id: number) =>
  request.delete({ url: '/saas/edu-schedule/delete?id=' + id })
