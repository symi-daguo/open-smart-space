/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 分享页的场景播放器
 *
 * <p>状态设计与「播放」的边界：
 * <ul>
 *   <li>{@code overrides} 是唯一的播放态。原始方案数据一个字都不改，
 *       所以「复位」只要清空它，不需要重新请求接口。</li>
 *   <li>点场景 = 瞬间到目标态（真实 HA 场景的语义：按一下，灯同时到目标状态）。
 *       终态由调用方一次算好铺上，这里只跑进度条，不再按 delayMs 逐条改状态。</li>
 * </ul>
 *
 * <p><b>不下发真机</b>：这个 composable 只改前端对象。
 * 客户在微信里点「回家模式」，业主家的灯不会真的亮 —— 这是有意的，
 * 理由见 {@code PlanSharePublicController} 的注释。
 */
import { onBeforeUnmount, ref, type Ref } from 'vue'
import type { DeviceVisual } from '@/api/saas/plan/designer'
import type { SharedPlanVO, SharedScene } from '@/api/saas/plan/share'
import { playScene } from './scenePlayer'

/** 进度条刷新间隔：50ms 够顺滑，也不会让主线程一直忙 */
const TICK_MS = 50

export const useSharePlayer = (data: Ref<SharedPlanVO | null>) => {
  /** 点位编号 → 播放中的视觉状态；为空表示用原始状态 */
  const overrides = ref<Record<string, DeviceVisual>>({})
  const activeSceneId = ref<any>(null)
  const playing = ref(false)
  const progress = ref(0)

  let cancel: (() => void) | null = null
  let tickTimer: number | null = null
  let totalMs = 0

  const clearTimers = () => {
    cancel?.()
    cancel = null
    if (tickTimer !== null) {
      window.clearInterval(tickTimer)
      tickTimer = null
    }
  }

  /** 停：保留当前画面（客户看到的效果不该被清掉） */
  const stop = () => {
    clearTimers()
    playing.value = false
  }

  /** 复位：回到方案原始状态 */
  const reset = () => {
    clearTimers()
    overrides.value = {}
    activeSceneId.value = null
    playing.value = false
    progress.value = 0
  }

  const play = (scene: SharedScene) => {
    clearTimers()
    // 每次都从原始状态起播：连点两个场景时，第二个不该继承第一个的残留
    overrides.value = {}
    activeSceneId.value = scene.id
    playing.value = true
    progress.value = 0

    const entityItemMap = data.value?.entityItemMap || {}
    const actions = scene.actions || []
    totalMs = actions.reduce((max, a) => Math.max(max, Number(a.delayMs) || 0), 0)

    /*
     * 排程只负责进度条，**一个字节的 overrides 都不写**。
     *
     * 终态由 share/index.vue 的 buildSceneOverrides 在点击时同步铺好。
     * 这里若再按 delayMs 逐条写，基准已被终态污染：场景「回家」t=0 亮度 100、
     * t=1200 亮度 30 时，t=0 那条会以 30% 为基准再算一遍 100%（灯先满亮），
     * t=1200 掉回 30%；含 toggle 的场景更会翻转两次得到相反结果。
     */
    cancel = playScene(
      actions,
      (entityId) => {
        const id = entityItemMap[entityId]
        return id === undefined || id === null ? null : String(id)
      },
      () => {}
    )

    if (totalMs <= 0) {
      // 动作全在 0ms：没有进度可走，直接算播完
      progress.value = 1
      playing.value = false
      cancel?.()
      cancel = null
      return
    }

    const startedAt = Date.now()
    tickTimer = window.setInterval(() => {
      const ratio = Math.min(1, (Date.now() - startedAt) / totalMs)
      progress.value = ratio
      if (ratio >= 1) {
        clearTimers()
        playing.value = false
        // 留一点点尾量：最后一条动作的 CSS 过渡（灯渐亮/窗帘滑动）还没跑完
        window.setTimeout(() => {
          progress.value = 0
        }, 400)
      }
    }, TICK_MS)
  }

  onBeforeUnmount(() => {
    clearTimers()
  })

  /** 给画布用的点位：叠加播放态后返回（不改原始对象） */
  const itemsWithOverrides = (items: any[] = []) =>
    items.map((it) => {
      const override = overrides.value[String(it.id)]
      return override ? { ...it, deviceVisual: override } : it
    })

  return {
    overrides,
    activeSceneId,
    playing,
    progress,
    play,
    reset,
    stop,
    itemsWithOverrides
  }
}
