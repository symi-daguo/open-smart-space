/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 锚定卡片的定位
 *
 * <p>从 DevicePopup 里拆出来，只为守住「单文件 ≤300 行」的硬约束：
 * 这里全是纯几何（视口坐标 / 翻转 / 夹取 / 二次测量），和卡片内容无关。
 *
 * <p>坐标口径：`anchor` 是**视口坐标**（getBoundingClientRect 的中心），
 * 卡片用 `position: fixed` + 内联 left/top，所以不需要减滚动偏移。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type Ref } from 'vue'

export type AnchorPoint = { x: number; y: number }
export type Placement = 'auto' | 'left' | 'right'

/** 卡片宽度 */
export const CARD_W = 272
/** 卡片最大高度：内容多时内部滚动，不再往下撑 */
export const CARD_MAX_H = 420
/** 卡片与点位之间的间距（也是箭头探出的那一段） */
export const GAP = 18
/** 与视口左右边缘的安全距离 */
const EDGE = 12
/** 与视口上下边缘的安全距离 */
const V_EDGE = 16
/** 右侧剩余空间不足「卡片宽 + 间距 + 16」时翻到左侧 */
const FLIP_ROOM = 16
/** 首次估算高度：挂载后立刻用真实高度校正，避免卡片「跳一下」 */
const EST_H = 320

const clamp = (v: number, min: number, max: number) => Math.min(max, Math.max(min, v))

export function useAnchorCard(
  props: { anchor?: AnchorPoint | null; placement?: Placement },
  /** 卡片根元素：量真实宽高用（由调用方持有，模板里 `ref="cardRef"` 绑上） */
  cardRef: Ref<HTMLElement | undefined>,
  getKey?: () => any
) {
  const cardW = ref(CARD_W)
  const cardH = ref(EST_H)
  const vw = ref(typeof window === 'undefined' ? 1280 : window.innerWidth)
  const vh = ref(typeof window === 'undefined' ? 800 : window.innerHeight)
  /** 实测高度拿到前先隐藏，否则会先按估算值画一帧再挪位置 */
  const measured = ref(false)
  /** 窄屏：不锚定，走 CSS 底部抽屉 */
  const narrow = ref(false)

  const geom = computed(() => {
    const a = props.anchor
    if (!a) {
      return {
        left: Math.max(EDGE, (vw.value - cardW.value) / 2),
        top: Math.max(V_EDGE, (vh.value - cardH.value) / 2),
        side: 'right' as 'left' | 'right'
      }
    }
    // 先按「点位右侧」算；右侧剩下的宽度不够卡片 + 间距 + 边距就翻到左侧
    const fitRight = vw.value - a.x >= cardW.value + GAP + FLIP_ROOM
    const side: 'left' | 'right' =
      props.placement === 'left' ? 'left' : props.placement === 'right' ? 'right' : fitRight ? 'right' : 'left'
    const rawLeft = side === 'right' ? a.x + GAP : a.x - cardW.value - GAP
    return {
      left: clamp(rawLeft, EDGE, Math.max(EDGE, vw.value - cardW.value - EDGE)),
      top: clamp(a.y - cardH.value / 2, V_EDGE, Math.max(V_EDGE, vh.value - cardH.value - V_EDGE)),
      side
    }
  })

  const cardStyle = computed(() => {
    if (narrow.value) {
      return null
    }
    const g = geom.value
    return {
      left: `${g.left}px`,
      top: `${g.top}px`,
      width: `${cardW.value}px`,
      maxHeight: `${CARD_MAX_H}px`,
      visibility: measured.value ? undefined : ('hidden' as const)
    }
  })

  const arrowStyle = computed(() => {
    if (narrow.value || !props.anchor) {
      return { display: 'none' }
    }
    // 箭头跟随点位在卡片上的垂直位置，并夹在卡片内部（别探出圆角）
    const top = clamp(props.anchor.y - geom.value.top - 4, 14, Math.max(14, cardH.value - 22))
    return { top: `${top}px` }
  })

  const measure = () => {
    const el = cardRef.value
    if (!el) {
      return
    }
    const r = el.getBoundingClientRect()
    if (!narrow.value && r.width > 0) {
      cardW.value = Math.round(r.width)
    }
    if (r.height > 0) {
      cardH.value = Math.min(CARD_MAX_H, Math.round(r.height))
    }
    measured.value = true
  }

  const syncViewport = () => {
    vw.value = window.innerWidth
    vh.value = window.innerHeight
    narrow.value = window.matchMedia('(max-width: 640px)').matches
  }

  const onResize = () => {
    syncViewport()
    nextTick(measure)
  }

  // 换点位后内容高度不同，重新量一次才能垂直居中
  if (getKey) {
    watch(getKey, () => nextTick(measure))
  }

  onMounted(() => {
    syncViewport()
    window.addEventListener('resize', onResize)
    nextTick(measure)
  })

  onBeforeUnmount(() => window.removeEventListener('resize', onResize))

  return { cardStyle, arrowStyle, geom, measured, measure }
}
