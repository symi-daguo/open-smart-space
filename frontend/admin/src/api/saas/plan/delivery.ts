/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 方案交付概览
 *
 * 与方案列表（财务视角）分开：这边回答「走到哪一步、还差什么」，
 * 那边回答「赚多少、毛利多少」。同一张卡片塞两套数字，两类人都得找。
 */
export interface PlanDeliveryVO {
  planId: number
  planNo?: string
  planName: string
  projectName?: string
  customerId?: number
  customerName?: string
  status?: number
  discount?: number
  totalAmount?: number
  finalAmount?: number

  floorplanId?: number
  floorplanUrl?: string
  floorplanName?: string

  roomCount: number
  itemCount: number
  placedCount: number
  boundCount: number
  shareCount: number
  lastViewTime?: string
  updateTime?: string

  /** 0 待传图 / 1 已传图 / 2 已布点 / 3 已绑设备 / 4 已分享 */
  stage: number
  stageName: string
  /** 还差什么才能交付（空 = 齐了） */
  todo?: string
}

export const getPlanDeliveryPage = async (params: any) => {
  return await request.get({ url: '/saas/plan/delivery/page', params })
}

/**
 * 阶段 → 标签配色
 *
 * 只在这里定义一次：卡片、户型图页、后续的方案册都用它，
 * 否则同一个「已绑设备」在两个页面显示成两种颜色，看着像不同状态。
 */
export const PLAN_STAGE_META: Record<number, { label: string; type: string; hint: string }> = {
  0: { label: '待传图', type: 'warning', hint: '还没上传户型图，客户看不到任何图形' },
  1: { label: '已传图', type: 'info', hint: '图有了，还没划分房间或没放点位' },
  2: { label: '已布点', type: 'primary', hint: '点位还没全部绑设备，场景跑不通' },
  3: { label: '已绑设备', type: 'success', hint: '可以生成分享链接发给客户' },
  4: { label: '已分享', type: 'success', hint: '链接已发出，能看客户打开了几次' }
}
