/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 模板卡片：roomCount / productCount 由后端按 plan_template_item 聚合 */
export interface PlanTemplateVO {
  id: string
  name: string
  description?: string
  roomCount?: number
  productCount?: number
  totalAmount?: number
  finalAmount?: number
  discount?: number
  createTime?: string
}

/** 模板分页：只返回 is_template = 1 的方案 */
export const getTemplatePage = async (params: any) => {
  return await request.get({ url: '/saas/plan/template/page', params })
}

/** 另存为模板：复制源方案的主表 / 房间 / 明细（不复制户型图与点位坐标） */
export const createTemplate = async (data: { planId: string; name: string; description?: string }) => {
  return await request.post({ url: '/saas/plan/template/create', data })
}

/** 套用模板：按模板的房间与产品清单建新方案，金额按当前产品价重算 */
export const applyTemplate = async (data: {
  templateId: string
  customerId: string
  name: string
  projectName?: string
  description?: string
}) => {
  return await request.post({ url: '/saas/plan/template/apply', data })
}

export const deleteTemplate = async (id: string) => {
  return await request.delete({ url: '/saas/plan/template/delete?id=' + id })
}
