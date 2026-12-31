/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 点位图图标库 API
 *
 * 路径前缀 /saas/product/point-icon：图标是产品主数据的一部分，
 * 产品表单要选它，方案设计器要按 icon_key 认它。
 */

/** 点位类型选项；value 必须与后端 plan_item.point_type / prd_point_icon.point_type 一致 */
export const POINT_TYPE_OPTIONS = [
  { value: 1, label: '灯' },
  { value: 2, label: '开关' },
  { value: 3, label: '插座' },
  { value: 4, label: '传感器' },
  { value: 5, label: '窗帘' },
  { value: 6, label: '空调' },
  { value: 7, label: '面板' },
  { value: 8, label: '其他' }
]

/** 类型编号 → 中文；后端也会返回 pointTypeName，这里用于本地兜底 */
export const pointTypeLabel = (type?: number | null): string =>
  POINT_TYPE_OPTIONS.find((item) => item.value === type)?.label || '其他'

export interface PointIconVO {
  /** 雪花 id 一律用 string（后端 Long 序列化成字符串，转 number 会丢精度） */
  id?: string
  name: string
  /** 英文标识，如 light-ceiling；租户内唯一 */
  iconKey: string
  /** 位图预览地址；为空时用 svgContent 渲染 */
  imageUrl?: string
  svgContent?: string
  /** 1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他 */
  pointType: number
  pointTypeName?: string
  sort?: number
  enabled?: boolean
  createTime?: string
  /** 图标集：mdi / lucide / tabler（与 iconKey 前缀一致） */
  iconSet?: string
  /** 中文别名，逗号分隔；按产品名匹配图标时命中它 */
  keywords?: string
  /** 是否该点位类型的默认图标 */
  isDefault?: boolean
}

export interface PointIconPageParams {
  pageNo: number
  pageSize: number
  name?: string
  iconKey?: string
  pointType?: number
  enabled?: boolean
}

/** 分页（图标库页面用） */
export const getPointIconPage = async (params: PointIconPageParams) => {
  return await request.get({ url: '/saas/product/point-icon/page', params })
}

/**
 * 全部启用图标（不分页）
 *
 * 设计器面板和产品表单下拉都用它：图标是「几十条」量级的主数据，
 * 一次拉全比每次带条件查更省事，也不会出现「下拉里搜不到刚建的图标」。
 */
export const getPointIconListAll = async (pointType?: number): Promise<PointIconVO[]> => {
  return await request.get({ url: '/saas/product/point-icon/list-all', params: { pointType } })
}

export const createPointIcon = async (data: PointIconVO) => {
  return await request.post({ url: '/saas/product/point-icon/create', data })
}

export const updatePointIcon = async (data: PointIconVO) => {
  return await request.put({ url: '/saas/product/point-icon/update', data })
}

export const deletePointIcon = async (id: string) => {
  return await request.delete({ url: '/saas/product/point-icon/delete?id=' + id })
}

/**
 * 上传图标图片
 *
 * 返回的是 CommonResult（不是直接返回 URL）：和 el-upload 的 on-success 约定一致，
 * 调用方从 res.data 里取地址。
 */
export const uploadPointIconImage = async (file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  return await request.upload({ url: '/saas/product/point-icon/upload-image', data: formData })
}
