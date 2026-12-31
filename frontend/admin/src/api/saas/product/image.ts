/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 图片类型字典。中文名后端也会返回 imageTypeName，这里只用于下拉选项 */
export const IMAGE_TYPE_OPTIONS = [
  { value: 1, label: '主图' },
  { value: 2, label: '场景图' },
  { value: 3, label: '参数图' },
  { value: 4, label: '安装图' },
  { value: 5, label: '其他' }
]

export interface ProductImageGroupVO {
  id?: string
  name: string
  parentId?: string
  sort?: number
  remark?: string
  /** 直属本组的图片数 */
  imageCount?: number
  /** 本组 + 子组的图片总数 */
  totalImageCount?: number
  children?: ProductImageGroupVO[]
}

export interface ProductImageVO {
  id?: string
  productId: string
  productName?: string
  url: string
  imageType?: number
  imageTypeName?: string
  groupId?: string
  sort?: number
  main?: boolean
  fileSize?: number
  width?: number
  height?: number
  createTime?: string
}

// ==================== 图片分组 ====================

export const getImageGroupList = async () => {
  return await request.get({ url: '/saas/product/image/group/list' })
}

export const createImageGroup = async (data: ProductImageGroupVO) => {
  return await request.post({ url: '/saas/product/image/group/create', data })
}

export const updateImageGroup = async (data: ProductImageGroupVO) => {
  return await request.put({ url: '/saas/product/image/group/update', data })
}

export const deleteImageGroup = async (id: string) => {
  return await request.delete({ url: '/saas/product/image/group/delete?id=' + id })
}

// ==================== 产品图片 ====================

/** 传 productId 拿某产品的图；传 groupId 拿某分组的图（分组页会顺带返回产品名） */
export const getImageList = async (params: { productId?: string; groupId?: string }) => {
  return await request.get({ url: '/saas/product/image/list', params })
}

export const createImage = async (data: ProductImageVO) => {
  return await request.post({ url: '/saas/product/image/create', data })
}

export const updateImage = async (data: Partial<ProductImageVO>) => {
  return await request.put({ url: '/saas/product/image/update', data })
}

export const deleteImage = async (id: string) => {
  return await request.delete({ url: '/saas/product/image/delete?id=' + id })
}

/** 设为主图：后端会同时把 prd_product.image_url 改成这张图 */
export const setMainImage = async (productId: string, imageId: string) => {
  return await request.post({ url: '/saas/product/image/set-main', data: { productId, imageId } })
}

export const batchCreateImage = async (data: {
  productId: string
  urls: string[]
  imageType?: number
  groupId?: string
}) => {
  return await request.post({ url: '/saas/product/image/batch-create', data })
}

/** 拖拽排序后一次性提交 */
export const updateImageSort = async (list: { id: string; sort: number }[]) => {
  return await request.put({ url: '/saas/product/image/sort', data: list })
}
