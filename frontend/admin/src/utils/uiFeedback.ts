/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */
import { reactive } from 'vue'

export type UiErrorType = 'offline' | 'timeout' | 'forbidden' | 'error'

export interface UiErrorState {
  type: UiErrorType
  message: string
  at: number
  route: string
  url?: string
}

/**
 * 全站数据状态单一反馈源：
 * - 请求层在 GET 失败、403、5xx、超时时写入；
 * - AppFeedbackBar 负责顶部提示与重试（保留已加载内容）；
 * - TableEmptyState 负责表格空数据 / 错误 / 无权限 / 超时的表内完整状态。
 * 只保存最近一次错误，路由切换或请求成功后清除。
 */
export const uiFeedback = reactive<{
  online: boolean
  error: UiErrorState | null
}>({
  online: typeof navigator === 'undefined' ? true : navigator.onLine,
  error: null
})

function currentRoute(): string {
  return typeof window !== 'undefined' ? window.location.pathname : ''
}

export function reportUiError(type: UiErrorType, message: string, url?: string) {
  uiFeedback.error = {
    type,
    message: message || '',
    at: Date.now(),
    route: currentRoute(),
    url: url || undefined
  }
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('app:api-state', { detail: uiFeedback.error }))
  }
}

export function clearUiError(url?: string) {
  // 同一页面可能有多个并行 GET：只有失败请求自身重试成功后才清除错误，
  // 其它 GET 成功不能冲掉当前错误态（否则错误条 / 表内错误态会瞬间消失）。
  if (url && uiFeedback.error?.url && uiFeedback.error.url !== url) return
  if (uiFeedback.error !== null) {
    uiFeedback.error = null
    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('app:api-state', { detail: null }))
    }
  }
}

/** 通知 AppView 重新挂载当前路由组件（保留路由、菜单与标签页，重新拉取当前页数据） */
export function triggerAppRefresh() {
  clearUiError()
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('app:refresh-view'))
  }
}
