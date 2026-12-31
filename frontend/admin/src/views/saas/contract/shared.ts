/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import type { TemplateFieldVO } from '@/api/saas/contract'

/**
 * 三页共用的小工具
 *
 * 只放「跨组件复用且与业务无关」的东西：JSON 兼容解析、blob 下载、复制、dataURL 转文件。
 */

/** 后端 jsonb 字段可能返回字符串，也可能已解析成对象/数组 */
export const parseJson = <T>(raw: unknown, fallback: T): T => {
  if (raw === null || raw === undefined || raw === '') return fallback
  if (typeof raw === 'string') {
    try {
      return JSON.parse(raw) as T
    } catch {
      return fallback
    }
  }
  return raw as T
}

/**
 * 模板字段归一化
 *
 * 后端 ContractFieldDef 的字段名是 page / width / height，历史数据或手写的
 * 标注备份里可能叫 pageNo / w / h，两种都吃；缺 key 或缺坐标的直接丢掉，
 * 否则标注器会渲染出一个 NaN 的框，点也点不中。
 */
export const parseFields = (raw: unknown): TemplateFieldVO[] => {
  const list = parseJson<any[]>(raw, [])
  if (!Array.isArray(list)) return []
  return list
    .filter((f) => f && typeof f.key === 'string' && f.key.trim() !== '')
    .map((f) => ({
      key: f.key,
      label: f.label || f.key,
      type: (f.type || 'text') as TemplateFieldVO['type'],
      page: Number(f.page ?? f.pageNo) || 1,
      coordMode: 'percent' as const,
      x: Number(f.x) || 0,
      y: Number(f.y) || 0,
      width: Number(f.width ?? f.w) || 0,
      height: Number(f.height ?? f.h) || 0,
      fontSize: f.fontSize ? Number(f.fontSize) : undefined
    }))
}

/** 每页标注底图：{ "1": "url" } */
export const parseBaseImages = (raw: unknown): Record<string, string> =>
  parseJson<Record<string, string>>(raw, {}) || {}

/** 触发浏览器下载，不依赖 utils/download（那边只提供 excel/word/zip 固定 MIME） */
export const saveBlob = (blob: Blob, fileName: string) => {
  const href = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = href
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  // 立即 revoke 在部分 Chromium 上会让下载拿到空文件，延后一拍
  setTimeout(() => URL.revokeObjectURL(href), 1000)
}

/** 复制文本：剪贴板 API 在非 https 下不可用，退回到 textarea */
export const copyText = async (text: string): Promise<boolean> => {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // 落到下面的兜底
  }
  try {
    const ta = document.createElement('textarea')
    ta.value = text
    ta.style.position = 'fixed'
    ta.style.opacity = '0'
    document.body.appendChild(ta)
    ta.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(ta)
    return ok
  } catch {
    return false
  }
}

/** canvas.toDataURL 的结果转成 File，用于上传到文件服务 */
export const dataURLToFile = (dataURL: string, fileName: string): File | null => {
  const arr = dataURL.split(',')
  if (arr.length < 2) return null
  const mimeMatch = arr[0].match(/:(.*?);/)
  const mime = mimeMatch ? mimeMatch[1] : 'image/png'
  const binary = atob(arr[1])
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
  return new File([bytes], fileName, { type: mime })
}

/** 合同编号常带斜杠，直接当文件名会丢层级 */
export const safeFileName = (name: string) => name.replace(/[\\/:*?"<>|]/g, '_')
