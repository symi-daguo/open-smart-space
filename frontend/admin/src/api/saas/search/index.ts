/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 全局搜索结果类型 */
export type GlobalSearchType = 'customer' | 'project' | 'product' | 'reception' | 'task' | string

/** 全局搜索条目（id 一律字符串，防雪花 id 精度丢失） */
export interface GlobalSearchItem {
  type: GlobalSearchType
  id: string
  title: string
  subtitle?: string
  /** 前端可直达路由（含 query） */
  route: string
  icon?: string
}

export interface GlobalSearchResp {
  keyword: string
  truncated: boolean
  items: GlobalSearchItem[]
}

/**
 * 全局命令面板实体搜索
 * 后端按当前用户权限码与数据范围过滤；无权限类型不返回。
 */
export const getGlobalSearch = (params: { keyword: string; limit?: number }) =>
  request.get<GlobalSearchResp>({ url: '/saas/search/global', params })
