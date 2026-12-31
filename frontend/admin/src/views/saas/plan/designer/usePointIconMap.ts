/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 点位图标解析（iconKey → 可渲染的东西）
 *
 * 图标现在有两种来源，必须在一处统一解析：
 *   ① 开源图标集：iconKey 形如 `mdi:ceiling-light`，直接用 <Icon :icon> 渲染（离线 @iconify/json）
 *   ② 用户上传的图片/内联 SVG：iconKey 是个自定义键，要查库拿 imageUrl 或 svgContent
 *
 * 为什么判断条件是「有没有冒号」：
 *   iconify 的名字规范就是 `集合:图标`，而自定义键（如历史数据的 `light-ceiling`）不含冒号。
 *   这条约定写在这里，画布和图标选择器都调它，不各写一遍 —— 以前抄成两份，
 *   结果图标库加字段后其中一处忘了改。
 *
 * 加载失败不抛错：图标只是装饰，拉不到就回退到按点位类型画的通用图标，
 * 不能因为图标库接口挂了让整个画布打不开。
 */
import { onMounted, ref } from 'vue'
import { getPointIconListAll, type PointIconVO } from '@/api/saas/product/pointIcon'
import { getAccessToken } from '@/utils/auth'
import { ensurePlanIcons } from './iconifyOffline'

/** 解析结果：iconify 名，或可直接塞进 <img> 的地址 */
// 模块一加载就注册离线图标集：画布与图标选择器都 import 本文件，
// 所以不存在「某个页面忘了注册导致图标空白」的情况。
ensurePlanIcons()

export interface IconRef {
  kind: 'iconify' | 'url'
  value: string
}

/** 图标能够被 <img> 直接渲染的地址：优先图片，其次内联 SVG，都没有返回空串 */
export const iconRenderUrl = (icon: PointIconVO): string => {
  if (icon.imageUrl) {
    return icon.imageUrl
  }
  if (icon.svgContent && icon.svgContent.trim().startsWith('<svg')) {
    return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(icon.svgContent)
  }
  return ''
}

/** iconKey 是否指向开源图标集（`mdi:xxx` 这种形式） */
export const isIconifyKey = (iconKey?: string | null): boolean => !!iconKey && iconKey.includes(':')

/**
 * 按产品名匹配图标
 *
 * 用途：拖一个「吸顶灯」到画布上，图标不该是默认的通用星星，应该自动变成吸顶灯。
 * 匹配顺序：先看点位类型内（避免「门磁」被「智能门锁」抢走），再看全库。
 * 返回命中的 iconKey，没命中返回空串（调用方保留默认图标）。
 */
export const matchIconByProductName = (
  icons: PointIconVO[],
  productName?: string | null,
  pointType?: number | null
): string => {
  const name = (productName || '').trim()
  if (!name || !icons.length) {
    return ''
  }
  const inType = pointType == null ? [] : icons.filter((i) => i.pointType === pointType)
  const pools = [inType, icons]
  // 长关键词优先：「人体存在传感器」应该命中「人体存在」而不是「人体」
  for (const pool of pools) {
    let best: { key: string; len: number } | null = null
    for (const icon of pool) {
      const words = (icon.keywords || '').split(',').map((w) => w.trim()).filter(Boolean)
      for (const w of words) {
        if (name.includes(w) && (!best || w.length > best.len)) {
          best = { key: icon.iconKey, len: w.length }
        }
      }
      // 图标名本身也参与匹配（「吸顶灯」三个字常常直接等于图标中文名）
      if (icon.name && name.includes(icon.name) && (!best || icon.name.length > best.len)) {
        best = { key: icon.iconKey, len: icon.name.length }
      }
    }
    if (best) {
      return best.key
    }
  }
  return ''
}

export const usePointIconMap = () => {
  const urlByKey = ref<Record<string, string>>({})
  const icons = ref<PointIconVO[]>([])

  const load = async () => {
    /*
     * 没有登录态就别去请求了。
     *
     * 这个接口是给「设计器」用的（要拿用户上传的图标），需要后台登录。
     * 但本文件也被客户分享页用（免登录）—— 不判断的话请求会 401，
     * axios 拦截器弹「登录超时，请重新登录！」把整个分享页盖住。
     *
     * 图标只是装饰：mdi 系走离线子集本来就能渲染，自定义上传的图标
     * 在分享页降级成通用图标即可，不能因为这个把页面挡住。
     */
    if (!getAccessToken()) {
      urlByKey.value = {}
      icons.value = []
      return
    }
    try {
      const list = (await getPointIconListAll()) || []
      icons.value = list
      const map: Record<string, string> = {}
      for (const icon of list) {
        const url = iconRenderUrl(icon)
        if (icon.iconKey && url) {
          map[icon.iconKey] = url
        }
      }
      urlByKey.value = map
    } catch {
      // 静默降级：画布回退到按 pointType 画通用图标
      urlByKey.value = {}
      icons.value = []
    }
  }

  onMounted(load)

  /** 统一解析：iconify 名 / 图片地址 / null（调用方回退通用图标） */
  const resolve = (iconKey?: string | null): IconRef | null => {
    if (!iconKey) {
      return null
    }
    if (isIconifyKey(iconKey)) {
      return { kind: 'iconify', value: iconKey }
    }
    const url = urlByKey.value[iconKey]
    return url ? { kind: 'url', value: url } : null
  }

  /** 兼容旧调用：只要图片地址（iconify 图标返回空串，由调用方另外处理） */
  const urlOf = (iconKey?: string | null): string => {
    const ref0 = resolve(iconKey)
    return ref0 && ref0.kind === 'url' ? ref0.value : ''
  }

  /** 按产品名匹配图标（见 matchIconByProductName 注释） */
  const matchByName = (productName?: string | null, pointType?: number | null) =>
    matchIconByProductName(icons.value, productName, pointType)

  return { icons, urlByKey, resolve, urlOf, matchByName, reload: load }
}
