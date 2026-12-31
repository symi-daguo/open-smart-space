/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduClassVO {
  id?: number
  code?: string
  name: string
  courseId: number
  teacherId?: number
  startDate?: string
  endDate?: string
  classroom?: string
  capacity?: number
  enrolled?: number
  fee?: number
  status: number
  remark?: string
}

export const getClassPage = (params: any) => request.get({ url: '/saas/edu-class/page', params })
export const getClassList = () => request.get({ url: '/saas/edu-class/list' })
export const getClass = (id: number) => request.get({ url: '/saas/edu-class/get?id=' + id })
export const createClass = (data: EduClassVO) => request.post({ url: '/saas/edu-class/create', data })
export const updateClass = (data: EduClassVO) => request.put({ url: '/saas/edu-class/update', data })
export const deleteClass = (id: number) => request.delete({ url: '/saas/edu-class/delete?id=' + id })
