/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface EduEnrollmentVO {
  id?: number
  studentId: number
  classId: number
  fee?: number
  paidAmount?: number
  payStatus?: number
  status?: number
  remark?: string
}

export const getEnrollmentPage = (params: any) =>
  request.get({ url: '/saas/edu-enrollment/page', params })
export const getEnrollment = (id: number) =>
  request.get({ url: '/saas/edu-enrollment/get?id=' + id })
export const createEnrollment = (data: EduEnrollmentVO) =>
  request.post({ url: '/saas/edu-enrollment/create', data })
export const updateEnrollment = (data: EduEnrollmentVO) =>
  request.put({ url: '/saas/edu-enrollment/update', data })
export const deleteEnrollment = (id: number) =>
  request.delete({ url: '/saas/edu-enrollment/delete?id=' + id })
export const approveEnrollment = (id: number) =>
  request.put({ url: '/saas/edu-enrollment/approve?id=' + id })
export const rejectEnrollment = (id: number) =>
  request.put({ url: '/saas/edu-enrollment/reject?id=' + id })
export const cancelEnrollment = (id: number) =>
  request.put({ url: '/saas/edu-enrollment/cancel?id=' + id })
