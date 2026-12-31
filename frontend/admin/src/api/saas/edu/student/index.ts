/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduStudentVO {
  id?: number
  code?: string
  name: string
  phone?: string
  gender?: number
  birthday?: string
  avatar?: string
  source?: string
  company?: string
  position?: string
  level?: number
  totalHours?: number
  consumedHours?: number
  status: number
  remark?: string
}

export const getStudentPage = (params: any) => request.get({ url: '/saas/edu-student/page', params })
export const getStudentList = () => request.get({ url: '/saas/edu-student/list' })
export const getStudent = (id: number) => request.get({ url: '/saas/edu-student/get?id=' + id })
export const createStudent = (data: EduStudentVO) => request.post({ url: '/saas/edu-student/create', data })
export const updateStudent = (data: EduStudentVO) => request.put({ url: '/saas/edu-student/update', data })
export const deleteStudent = (id: number) => request.delete({ url: '/saas/edu-student/delete?id=' + id })
