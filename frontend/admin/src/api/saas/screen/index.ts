/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface ScreenWidgetVO {
  id: number
  widgetKey: string
  widgetType: 'kpi' | 'chart' | 'panel' | string
  label: string
  enabled: boolean
  sort: number
  remark?: string
  configJson?: string
}

export const getScreenWidgetList = () =>
  request.get({ url: '/saas/screen/config/list' })

export const updateScreenWidget = (data: Partial<ScreenWidgetVO> & { id: number }) =>
  request.put({ url: '/saas/screen/config/update', data })

export interface ScreenShareTokenVO {
  token: string
  enabled: boolean
}

/** 当前租户的大屏分享 token（不存在时后端自动生成） */
export const getScreenShareToken = () =>
  request.get({ url: '/saas/screen/config/share-token' })

/** 重置分享 token：旧的大屏地址立即失效 */
export const resetScreenShareToken = () =>
  request.post({ url: '/saas/screen/config/share-token/reset' })
