/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 演示页的场景播放
 *
 * <p><b>为什么要单独一个 composable</b>：演示页的设备状态本来就来自后端
 * （`designer/get` 的 `deviceVisual`）。播场景时要在**不写库**的前提下让舞台动起来 ——
 * 做法是直接改内存里的 visual，播完停在终态，切走再回来会重新拉接口回到真实状态。
 *
 * <p><b>三个必须做对的点</b>：
 * <ol>
 *   <li><b>进页面先存快照</b>：不存就没法「切场景前复位」，两次场景会叠加，
 *       客户看到的是「观影模式里还有一盏主灯亮着」；</li>
 *   <li><b>切场景必须先取消旧排程</b>：`setTimeout` 不会自己停，
 *       旧场景的后续动作会打到新场景上，看起来像设备乱跳；</li>
 *   <li><b>同一盏灯可能被多条动作命中</b>（温馨场景第一步全关、后面再逐个开），
 *       所以要按 `delayMs` 逐条应用，不要按 itemId 去重 —— 那正是「入夜」的动线。</li>
 * </ol>
 */
import { onBeforeUnmount, ref } from 'vue'
import type { DeviceVisual, DesignerItem } from '@/api/saas/plan/designer'
import type { PlanScene, PlanSceneAction } from '@/api/saas/plan/designer'
import { applyActionToVisual } from './scenePlayer'

type VisualOverlay = Record<string, DeviceVisual>

export interface ScenePlayHooks {
  /** 某条动作在画面上落地的同一刻触发，调用方据此下发真机 */
  onAction?: (action: PlanSceneAction, item: DesignerItem) => void
  /** 整轮播放结束时触发，调用方据此汇总下发结果 */
  onFinish?: () => void
}

export const useScenePlay = (getItems: () => DesignerItem[], hooks: ScenePlayHooks = {}) => {
  /** 进入时的原始视觉快照：itemId → visual 深拷贝 */
  const snapshot: VisualOverlay = {}
  let timers: number[] = []

  const playing = ref(false)
  const activeCode = ref<string | null>(null)
  const activeName = ref('')
  /** 已执行的动作条数 / 总数，用于进度条 */
  const step = ref(0)
  const stepTotal = ref(0)
  /** 正在变化的那几个点位（用来做高亮） */
  const steppedItemIds = ref<string[]>([])

  /** 把当前所有点位的 visual 存一份，复位时用 */
  const takeSnapshot = () => {
    for (const item of getItems() || []) {
      const key = String(item.id)
      const visual = (item as any).deviceVisual as DeviceVisual | undefined
      if (visual) {
        snapshot[key] = JSON.parse(JSON.stringify(visual))
      }
    }
  }

  /** 复位到进页面时的状态（不写库） */
  const reset = () => {
    cancel()
    for (const item of getItems() || []) {
      const key = String(item.id)
      const original = snapshot[key]
      if (original) {
        ;(item as any).deviceVisual = JSON.parse(JSON.stringify(original))
      }
    }
    activeCode.value = null
    activeName.value = ''
    step.value = 0
    stepTotal.value = 0
    steppedItemIds.value = []
  }

  const cancel = () => {
    timers.forEach((t) => window.clearTimeout(t))
    timers = []
    playing.value = false
  }

  /**
   * 播一个场景
   *
   * @param speed 倍速，<1 更慢（讲解时用）；默认 1
   */
  const play = (scene: PlanScene, speed = 1) => {
    // 先取消旧排程 + 复位，否则两次场景会叠加
    reset()
    const items = getItems() || []
    const byId = new Map<string, DesignerItem>()
    for (const it of items) {
      byId.set(String(it.id), it)
    }

    const actions = (scene.actions || []).slice().sort((a, b) => (a.delayMs || 0) - (b.delayMs || 0))
    if (!actions.length) {
      return
    }

    activeCode.value = scene.code
    activeName.value = scene.name
    playing.value = true
    step.value = 0
    stepTotal.value = actions.length
    steppedItemIds.value = []

    const lastDelay = actions[actions.length - 1]?.delayMs || 0
    actions.forEach((action: PlanSceneAction, index: number) => {
      const item = byId.get(String(action.itemId))
      if (!item) {
        return
      }
      const delay = Math.max(0, Number(action.delayMs) || 0) / Math.max(0.2, speed)
      timers.push(
        window.setTimeout(() => {
          const current = (item as any).deviceVisual as DeviceVisual | undefined
          if (!current) {
            return
          }
          ;(item as any).deviceVisual = applyActionToVisual(current, {
            entityId: action.entityId,
            domain: action.domain,
            service: action.service,
            delayMs: action.delayMs,
            data: action.data
          } as any)
          step.value = index + 1
          steppedItemIds.value = [String(action.itemId)]
          // 视觉落地与真机下发走同一刻，两条时间轴不各走各的
          hooks.onAction?.(action, item)
        }, delay)
      )
    })

    // 收尾：播放态结束，停在终态（不自动复位 —— 客户可能想接着手动调）
    timers.push(
      window.setTimeout(() => {
        playing.value = false
        steppedItemIds.value = []
        hooks.onFinish?.()
      }, lastDelay / Math.max(0.2, speed) + 600)
    )
  }

  onBeforeUnmount(cancel)

  return {
    playing,
    activeCode,
    activeName,
    step,
    stepTotal,
    steppedItemIds,
    takeSnapshot,
    play,
    reset,
    cancel
  }
}
