/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */
import { onBeforeUnmount, onMounted, ref } from 'vue'
import type { Ref } from 'vue'

/**
 * 响应式媒体查询：用于少数必须按视口切换挂载位置的场景（例如 FMS 账套选择器
 * 桌面在顶栏、≤1024px 移到页面筛选行）。仅按视口切换渲染位置，样式断点仍由 CSS 控制。
 */
export function useMediaQuery(query: string): Ref<boolean> {
  const matches = ref(typeof window !== 'undefined' ? window.matchMedia(query).matches : false)
  let mql: MediaQueryList | undefined

  const update = () => {
    matches.value = !!mql?.matches
  }

  onMounted(() => {
    mql = window.matchMedia(query)
    update()
    mql.addEventListener?.('change', update)
  })

  onBeforeUnmount(() => {
    mql?.removeEventListener?.('change', update)
  })

  return matches
}
