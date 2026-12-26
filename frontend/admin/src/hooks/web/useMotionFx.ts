import { animate, type AnimationPlaybackControls } from 'motion-v'
import { usePreferredReducedMotion } from '@vueuse/core'
import { computed, onUnmounted, ref, watch, type Ref } from 'vue'

/**
 * 全站统一动效 tokens。
 *
 * 为什么集中在这里：之前各页面各写 `transition: all .3s ease`，
 * 时长和缓动五花八门，同一屏里两个卡片一个 200ms 一个 400ms，
 * 看起来就是「卡」而不「顺」。统一成三档之后，节奏才一致。
 */
export const FX = {
  /** 微交互：hover、按下、checkbox */
  fast: 0.18,
  /** 常规：卡片进出、展开收起 */
  base: 0.28,
  /** 大块：页面区块、抽屉、整屏过渡 */
  slow: 0.45,
  /** 减速曲线：起步快、收尾稳，界面动效最常用 */
  ease: 'easeOut' as const,
  /** 弹簧：拖拽、回弹、布局重排 */
  spring: { type: 'spring' as const, stiffness: 320, damping: 30 }
}

/** 列表逐项入场的延迟步长（秒）。超过 8 项就封顶，否则最后一项要等太久。 */
export const STAGGER_STEP = 0.045
export const staggerDelay = (index: number, step = STAGGER_STEP) =>
  Math.min(index, 8) * step

/** 系统是否要求减少动效（`prefers-reduced-motion: reduce`） */
export function useReducedMotionSafe() {
  const pref = usePreferredReducedMotion()
  const isReduced = computed(() => pref.value === 'reduce')
  return { isReduced }
}

/** vMotion 预设：自下淡入，最通用的「出现」 */
export const fadeUp = {
  initial: { opacity: 0, y: 16 },
  animate: { opacity: 1, y: 0, transition: { duration: FX.base, ease: FX.ease } }
}

/** vMotion 预设：纯淡入，用于不希望移动的容器（表格、图表） */
export const fadeIn = {
  initial: { opacity: 0 },
  animate: { opacity: 1, transition: { duration: FX.base, ease: FX.ease } }
}

/** vMotion 预设：轻微放大淡入，用于弹窗、卡片详情 */
export const scaleIn = {
  initial: { opacity: 0, scale: 0.96 },
  animate: { opacity: 1, scale: 1, transition: { duration: FX.base, ease: FX.ease } }
}

/** 列表项预设工厂：带序号，自动错开 */
export const fadeUpAt = (index: number) => ({
  initial: { opacity: 0, y: 12 },
  animate: {
    opacity: 1,
    y: 0,
    transition: { duration: FX.base, ease: FX.ease, delay: staggerDelay(index) }
  }
})

export interface CountUpOptions {
  /** 动画时长（秒） */
  duration?: number
  /** 小数位；默认 0 */
  decimals?: number
  /** 千分位分隔；默认 true */
  thousands?: boolean
  /** 前缀/后缀（如 ¥ / %） */
  prefix?: string
  suffix?: string
}

/**
 * 数字滚动。
 *
 * 用于 KPI、金额、大屏指标 —— 数字从 0 滚到目标值，比直接跳变更容易被眼睛捕捉。
 *
 * 三个必须处理的点：
 * 1. **目标为 null/undefined/NaN 时显示 0**，不能显示 NaN
 * 2. **系统要求减少动效时直接赋值**，不做补间
 * 3. **组件卸载/目标变化时停掉上一段动画**，否则旧动画会把值写回来（出现「数字乱跳」）
 */
export function useCountUp(
  target: Ref<number | null | undefined>,
  options: CountUpOptions = {}
) {
  const { duration = 0.9, decimals = 0, thousands = true, prefix = '', suffix = '' } = options
  const { isReduced } = useReducedMotionSafe()

  const display = ref(format(0))
  let controls: AnimationPlaybackControls | null = null

  function format(v: number) {
    const fixed = Number.isFinite(v) ? v.toFixed(decimals) : (0).toFixed(decimals)
    const [int, dec] = fixed.split('.')
    const intFmt = thousands ? int.replace(/\B(?=(\d{3})+(?!\d))/g, ',') : int
    return prefix + (dec ? `${intFmt}.${dec}` : intFmt) + suffix
  }

  function run(to: number, from = 0) {
    controls?.stop()
    if (isReduced.value || !Number.isFinite(to)) {
      display.value = format(Number.isFinite(to) ? to : 0)
      return
    }
    controls = animate(from, to, {
      duration,
      ease: 'easeOut',
      onUpdate: (v) => {
        display.value = format(v)
      },
      onComplete: () => {
        display.value = format(to)
      }
    })
  }

  watch(
    target,
    (v, old) => {
      const to = typeof v === 'number' && Number.isFinite(v) ? v : 0
      // 首次从 0 开始；后续从当前值开始，避免每次都从 0 重滚（那会像「刷新了」）
      const from = typeof old === 'number' && Number.isFinite(old) ? old : 0
      run(to, from)
    },
    { immediate: true }
  )

  onUnmounted(() => controls?.stop())

  return { display }
}
