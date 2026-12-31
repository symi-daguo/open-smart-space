/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduTeacherVO {
  id?: number
  name: string
  avatar?: string
  phone?: string
  title?: string
  expertise?: string
  intro?: string
  hourlyRate?: number
  totalHours?: number
  status: number
  sort?: number
}

export const getTeacherPage = (params: any) => request.get({ url: '/saas/edu-teacher/page', params })
export const getTeacherList = () => request.get({ url: '/saas/edu-teacher/list' })
export const getTeacher = (id: number) => request.get({ url: '/saas/edu-teacher/get?id=' + id })
export const createTeacher = (data: EduTeacherVO) => request.post({ url: '/saas/edu-teacher/create', data })
export const updateTeacher = (data: EduTeacherVO) => request.put({ url: '/saas/edu-teacher/update', data })
export const deleteTeacher = (id: number) => request.delete({ url: '/saas/edu-teacher/delete?id=' + id })
