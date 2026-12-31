/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export const getCampaignPage = (params: any) => request.get({ url: '/saas/customer/campaign/page', params })
export const saveCampaign = (data: any) => request.post({ url: '/saas/customer/campaign/save', data })
export const deleteCampaign = (id: string) => request.delete({ url: '/saas/customer/campaign/delete', params: { id } })
export const getOperatingMap = (deptId?: number) =>
  request.get({ url: '/saas/customer/campaign/operating-map', params: deptId ? { deptId } : {} })
