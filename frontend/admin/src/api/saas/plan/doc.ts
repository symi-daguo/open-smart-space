/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 方案交付册
 *
 * 一套方案一本册子：文案页可编辑，数据页（空间/场景/设备/户型）正文由服务端实时装配。
 * 前端不做「拼数据」这件事 —— 拼了之后 PDF 与分享页各拼一次，迟早不一致。
 */
export interface DocThemeVO {
  key: string
  name: string
  desc: string
  bg: string
  surface: string
  text: string
  sub: string
  accent: string
  dark: boolean
}

export interface DocSpaceVO {
  roomName: string
  areaSqm?: number
  itemCount: number
  products: string[]
}

export interface DocSceneVO {
  id: number
  name: string
  category?: string
  description?: string
  steps: string[]
  matchedActions: number
  totalActions: number
}

export interface DocDeviceRowVO {
  name: string
  roomName?: string
  entityId?: string
  stateText?: string
}

export interface DocDeviceGroupVO {
  domain: string
  label: string
  count: number
  rows: DocDeviceRowVO[]
}

export interface DocPointVO {
  no: number
  name: string
  roomName?: string
  x: number
  y: number
  /**
   * 设备图标（mdi:xxx）
   *
   * 册子上的点位以前只有一个编号绿点，客户看不出这个位置装的是筒灯还是窗帘电机。
   * 图标由后端按「产品配置 → 设备域」定好，前端不猜。
   */
  iconKey?: string
  /** 设备域：light / cover / switch / climate / sensor … */
  domain?: string
  /** 状态文案：开 · 60% / 关 / 制冷 24°C */
  stateText?: string
  /** 开关状态，用于画「开」时的发光环 */
  on?: boolean
  /** ha = 真实设备回读；local = 本地模拟 */
  source?: string
  /** 绑定的设备 id */
  deviceId?: number | string
}

export interface DocFloorplanVO {
  floorplanId?: number
  name?: string
  imageUrl?: string
  /** 装修渲染图：有就优先用，没有才用 SVG 现画 */
  renderImageLight?: string
  renderImageDark?: string
  imageWidth?: number
  imageHeight?: number
  points: DocPointVO[]
  /** 房间矩形：前端据此画带地板色的装修风格平面图 */
  rooms?: DocRoomRectVO[]
}

export interface DocRoomRectVO {
  name: string
  rectX: number
  rectY: number
  rectW: number
  rectH: number
  areaSqm?: number
}

export interface DocQuoteVO {
  totalAmount?: number
  discount?: number
  finalAmount?: number
  itemCount: number
  note?: string
  stripped?: boolean
}

/** 概览页指标（服务端实时算，前端只排版） */
export interface DocMetricVO {
  label: string
  /** 已经是格式化好的显示值，前端不做数值运算 */
  value: string
  unit?: string
}

export interface DocPageVO {
  type: string
  label: string
  heading?: string
  subtitle?: string
  body?: string
  bullets?: string[]
  quote?: string
  narration?: string
  enabled?: boolean
  /** false = 数据页，只能改标题 */
  editable?: boolean

  spaces?: DocSpaceVO[]
  scenes?: DocSceneVO[]
  devices?: DocDeviceGroupVO[]
  floorplan?: DocFloorplanVO
  quoteData?: DocQuoteVO
  /** 仅概览页：指标块，让这一页有内容可排 */
  metrics?: DocMetricVO[]
}

export interface PlanDocVO {
  planId: number
  theme: string
  themeDetail: DocThemeVO
  versionNo: number
  reviewedVersion: number
  reviewed: boolean
  pages: DocPageVO[]
}

export const getPlanDoc = async (planId: number | string) => {
  return await request.get({ url: '/saas/plan/doc/get', params: { planId } })
}

export const regeneratePlanDoc = async (planId: number | string) => {
  return await request.post({ url: '/saas/plan/doc/regenerate', params: { planId } })
}

export const savePlanDoc = async (data: {
  planId: number | string
  theme?: string
  pages: DocPageVO[]
}) => {
  return await request.put({ url: '/saas/plan/doc/save', data })
}

export const reviewPlanDoc = async (planId: number | string) => {
  return await request.post({ url: '/saas/plan/doc/review', params: { planId } })
}

export const getPlanDocThemes = async () => {
  return await request.get({ url: '/saas/plan/doc/themes' })
}

/** 页型配图（门店级） */
export interface DocPageImageVO {
  pageType: string
  imageUrl: string
}

/** 读取当前门店的页型配图 */
export const getDocPageImages = () => {
  return request.get<DocPageImageVO[]>({ url: '/saas/plan/doc/page-image/list' })
}

/**
 * 保存某页型的配图
 *
 * imageUrl 传空串表示清除 —— 后端会删掉这条记录，页面回到无图版式，
 * 不是「把地址改成空字符串」。
 */
export const saveDocPageImage = (data: { pageType: string; imageUrl: string }) => {
  return request.put({ url: '/saas/plan/doc/page-image/save', data })
}
