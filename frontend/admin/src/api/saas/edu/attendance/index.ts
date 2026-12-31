/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduAttendanceItem {
  id: number
  status: number
  remark?: string
}

export const getAttendancePage = (params: any) =>
  request.get({ url: '/saas/edu-attendance/page', params })
export const getAttendanceListBySchedule = (scheduleId: number) =>
  request.get({ url: '/saas/edu-attendance/list-by-schedule?scheduleId=' + scheduleId })
/** 按课次生成名单，返回本次新增条数（0 表示名单已齐） */
export const generateAttendance = (scheduleId: number) =>
  request.post({ url: '/saas/edu-attendance/generate?scheduleId=' + scheduleId })
/** 批量标记，items 里放要改的行 */
export const markAttendance = (items: EduAttendanceItem[]) =>
  request.put({ url: '/saas/edu-attendance/mark', data: { items } })
export const deleteAttendance = (id: number) =>
  request.delete({ url: '/saas/edu-attendance/delete?id=' + id })
