/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'

const { wsCache } = useCache()

export interface BrandConfigVO {
  id?: number
  brandName: string
  brandShort?: string
  slogan?: string
  companyName?: string
  logoLight?: string
  logoDark?: string
  logoMark?: string
  favicon?: string
  loginBg?: string
  /** 色彩配置 JSON 字符串，如 {"primary":"#2157ac","primaryEnd":"#2e6bd6"} */
  colorConfig?: string
  themeCode?: string
  copyright?: string
  icpNo?: string
  contactPhone?: string
  status?: number
  updateTime?: string
}

/** 预设主题（与 brand_theme 表一致） */
export const BRAND_THEMES = [
  { code: 'default', name: '靛蓝科技', primary: '#2157ac', primaryEnd: '#2e6bd6', accent: '#0FA99A' },
  { code: 'catering', name: '餐饮暖橙', primary: '#F97316', primaryEnd: '#F43F5E', accent: '#FBBF24' },
  { code: 'wellness', name: '康养青绿', primary: '#0D9488', primaryEnd: '#10B981', accent: '#38BDF8' },
  { code: 'hotel', name: '雅致金棕', primary: '#B45309', primaryEnd: '#D97706', accent: '#0EA5E9' }
]

/**
 * 取品牌配置
 *
 * 这个接口**不需要登录**（后端已在 permit-all_urls 放行），
 * 因为登录页也要显示品牌名与 Logo —— 否则只能写死，白标就没意义了。
 *
 * 租户标识必须显式带：
 *   首次访问时 localStorage 里还没有 tenantId（要登录时才写入），
 *   全局拦截器就不会设 tenant-id 头，后端会报「请求的租户标识未传递」。
 *   这里用「已缓存租户 → 环境变量默认租户」的顺序兜底。
 */
const resolveTenantId = (): string => {
  const cached = wsCache.get(CACHE_KEY.TenantId)
  if (cached) return String(cached)
  return (import.meta.env.VITE_APP_DEFAULT_TENANT_ID as string) || ''
}

export const getBrandConfig = async () => {
  return await request.get({
    url: '/saas/brand/get',
    headers: { 'tenant-id': resolveTenantId() }
  })
}

export const updateBrandConfig = async (data: BrandConfigVO) => {
  return await request.put({ url: '/saas/brand/update', data })
}

export const resetBrandConfig = async () => {
  return await request.put({ url: '/saas/brand/reset' })
}
