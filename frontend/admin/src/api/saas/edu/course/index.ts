/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduCourseVO {
  id?: number
  code?: string
  name: string
  cover?: string
  category?: string
  level: number
  summary?: string
  outline?: string
  durationHours?: number
  price?: number
  status: number
  sort?: number
}

export const getCoursePage = (params: any) => request.get({ url: '/saas/edu-course/page', params })
export const getCourseList = () => request.get({ url: '/saas/edu-course/list' })
export const getCourse = (id: number) => request.get({ url: '/saas/edu-course/get?id=' + id })
export const createCourse = (data: EduCourseVO) => request.post({ url: '/saas/edu-course/create', data })
export const updateCourse = (data: EduCourseVO) => request.put({ url: '/saas/edu-course/update', data })
export const deleteCourse = (id: number) => request.delete({ url: '/saas/edu-course/delete?id=' + id })
