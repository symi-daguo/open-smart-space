/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 演示视觉参数（底图暗度 + 点位图标亮度）
 *
 * 为什么独立成 composable：分享页 / 管理端演示页都要同一组可调参数，
 * 各自调用即可，靠 localStorage 保证「在一处调好，另一处打开就是同一档」。
 * 不引新库、不发请求，纯前端偏好。
 */
import { ref, watch } from 'vue'
import type { Ref } from 'vue'

/**
 * 最佳演示预设（逐档实测）：白底户型图上灯光看得见、点位图标清晰，
 * 又不压成「整屏黑框」。
 *
 * 实测 9 档截图 + PIL 亮度统计：dim 0→0.38 时灯光/底图对比 3.7→58.3（十几倍），
 * 墙体家具边缘能量仍保留 72%；再压到 0.65 对比虽到 95.6，但细节只剩 45%。
 *
 * 后来调整：客户要求「演示区整体是黑色」，0.38 压出来是灰底（白图纸乘 62% 亮度
 * 约等于 #9E9E9E），灯光仍然不够跳。取 0.55 作为折中 —— 对比度接近 0.65 档，
 * 户型轮廓还能认出（房间填充与墙线是矢量叠加，不受底图变暗影响）。
 * 用户在「演示效果」面板里仍可 0~0.92 自行调。
 * glow 0.70→1.00 时整体亮度几乎不变（133.2→133.0）、边缘能量反升（14.27→14.72），
 * 深色圆底 + 白图标最清晰。取 0.90 贴近实测最优并留一档微调余量，避免默认即顶格。
 */
export const BEST_PRESET = { dim: 0.55, glow: 0.90 } as const

const STORAGE_KEY = 'oss-demo-visual'
const DIM_MAX = 0.92

/** 夹到区间内；非法值 / NaN 一律回落默认，避免脏数据把画面调坏 */
const clamp = (v: unknown, min: number, max: number, fallback: number): number => {
  const n = Number(v)
  if (!Number.isFinite(n)) {
    return fallback
  }
  return Math.min(max, Math.max(min, n))
}

interface StoredVisual {
  dim?: unknown
  glow?: unknown
}

/** 读取偏好：隐私模式 / 配额满 / 脏数据都静默回落默认，绝不抛错 */
const readStored = (): StoredVisual => {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) {
      return {}
    }
    const parsed = JSON.parse(raw)
    return parsed && typeof parsed === 'object' ? (parsed as StoredVisual) : {}
  } catch {
    return {}
  }
}

export const useDemoVisual = () => {
  const stored = readStored()
  /** 底图暗度 0~0.92（只压户型底图，不压点位与灯光） */
  const dim: Ref<number> = ref(clamp(stored.dim, 0, DIM_MAX, BEST_PRESET.dim))
  /** 图标亮度 / 发光 0~1 */
  const glow: Ref<number> = ref(clamp(stored.glow, 0, 1, BEST_PRESET.glow))

  const persist = () => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ dim: dim.value, glow: glow.value }))
    } catch {
      /* 隐私模式 / 配额满：忽略即可，内存里的值仍然生效 */
    }
  }

  watch([dim, glow], persist)

  /** 一键恢复最佳演示效果 */
  const resetBest = () => {
    dim.value = BEST_PRESET.dim
    glow.value = BEST_PRESET.glow
  }

  return { dim, glow, resetBest }
}
