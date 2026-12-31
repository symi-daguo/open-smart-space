/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 3D 视口 WebGL2 能力探测与降级状态机（纯函数，不依赖 Vue / three）。
 *
 * three 0.187 的 WebGLRenderer 要求 WebGL2 上下文；浏览器未提供 WebGL2、
 * 或运行时上下文丢失 / 恢复时，页面需要给出清晰可见的降级空态，同时保留
 * 侧栏列表、筛选与 2D 统计数据的可用性。探测与状态归约从舞台引擎中抽出，
 * 便于在无浏览器环境下对判断逻辑做纯函数校验。
 */

/** 视口渲染状态：ok 正常渲染；unavailable 环境不支持 WebGL2；lost 上下文运行中丢失；restored 上下文已恢复、待重建 */
export type WebglStageState = 'ok' | 'unavailable' | 'lost' | 'restored'

export interface WebglProbeResult {
  /** 是否可拿到可用的 WebGL2 上下文 */
  supported: boolean
  /** 不支持时的中文原因（供降级提示使用） */
  reason: string | null
}

/** 事件：渲染上下文丢失 / 恢复 */
export type WebglContextEvent = 'lost' | 'restored'

/**
 * 探测 WebGL2 支持情况。
 *
 * @param canvas 可用于取上下文的画布；传空表示连画布元素都无法创建
 * @param getContext 注入取上下文方法（默认调用 canvas.getContext），便于单测替换
 */
export function probeWebgl2(
  canvas: HTMLCanvasElement | null | undefined,
  getContext?: (canvas: HTMLCanvasElement) => RenderingContext | null
): WebglProbeResult {
  if (!canvas) return { supported: false, reason: '无法创建画布元素' }
  const obtain = getContext || ((c) => c.getContext('webgl2'))
  let context: RenderingContext | null = null
  try {
    context = obtain(canvas)
  } catch {
    context = null
  }
  if (!context) return { supported: false, reason: '当前浏览器未返回可用的 WebGL2 上下文' }
  return { supported: true, reason: null }
}

/** 上下文事件归约：lost → lost；restored → restored；其它状态保持不变 */
export function reduceWebglState(prev: WebglStageState, event: WebglContextEvent): WebglStageState {
  if (event === 'lost') return 'lost'
  if (event === 'restored') return 'restored'
  return prev
}

/** 该状态是否处于降级（非正常渲染）分支 */
export function isFallbackState(state: WebglStageState): boolean {
  return state !== 'ok'
}

export interface WebglFallbackCopy {
  title: string
  body: string
  hint: string
  retryLabel: string
}

/** 按降级状态生成视口空态文案（不包含第三方品牌词） */
export function fallbackCopy(state: Exclude<WebglStageState, 'ok'>): WebglFallbackCopy {
  if (state === 'unavailable') {
    return {
      title: '当前浏览器不支持 WebGL2，3D 视图已降级',
      body: '3D 空间视口需要 WebGL2 渲染能力，当前浏览器未提供可用的 WebGL2 上下文。左侧空间包列表、右侧对象 / 场景清单与 2D 统计数据仍可正常查看与操作。',
      hint: '建议更换为支持 WebGL2 的现代浏览器后刷新本页；也可先在侧栏查看绑定状态与场景信息。',
      retryLabel: '重新检测 WebGL2'
    }
  }
  if (state === 'lost') {
    return {
      title: '3D 渲染上下文已丢失',
      body: '浏览器暂时回收了 WebGL 渲染上下文，3D 画面已暂停。侧栏的对象、场景与 2D 统计数据不受影响，仍可继续查看与筛选。',
      hint: '可尝试重新加载 3D 视图；若持续出现，请刷新页面后重试。',
      retryLabel: '重新加载 3D 视图'
    }
  }
  return {
    title: '渲染上下文已恢复',
    body: 'WebGL 渲染上下文已恢复，正在重新载入 3D 视图；若画面未自动恢复，可手动重新加载。',
    hint: '上下文恢复后模型与场景会按当前空间包重新装配，已选对象与筛选状态保留。',
    retryLabel: '重新加载 3D 视图'
  }
}
