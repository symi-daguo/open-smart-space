/**
 * 图表统一入口
 *
 * 为什么要有这个 composable：
 *   自研区原本有 5 处各自 `import * as echarts` 手写 init/resize/dispose，
 *   每一处都要重复写这几件事，而且写得不完全一样：
 *     - 有的只监听 window resize，侧栏折叠时图表宽度变了但不重绘
 *     - 有的没做「容器 0 宽保护」，v-show 隐藏时 init 会量到 0 宽，
 *       之后容器变宽了画布还是 0 宽、怎么点都不出来
 *     - 有的忘了 dispose，组件卸载后实例还挂着，来回切页面越来越卡
 *   代码量不大但每处都要记得做对，早晚漏一处。抽到这里只做一次。
 *
 * 为什么不直接用上游的 components/Echart：
 *   那个组件用 echarts 内置的 darkMode 配色，不走项目 Token，
 *   主题色改一次要在两个地方对齐；而且它只监听 window resize，
 *   侧栏折叠、v-show 显隐这类「容器变了但窗口没变」的场景不重绘。
 *   本项目所有图表都读 CSS 变量，所以这里保留读 Token 的做法。
 *
 * 用法：
 *   const { chartEl, render, cssVar } = useEchart(() => ({
 *     xAxis: { axisLabel: { color: cssVar('--text-secondary', '#909399') } },
 *     series: [...]
 *   }))
 *   <div ref="chartEl" style="width:100%;height:280px" />
 *
 * render 会在这些时机被调用：挂载后、主题切换后、容器尺寸变化后、手动调用时。
 */

import type { EChartsOption } from 'echarts'
import * as echarts from 'echarts'
import { onBeforeUnmount, onMounted, ref, watch, type Ref } from 'vue'
import { useAppStore } from '@/store/modules/app'

/**
 * 读全局 CSS 变量，拿不到就用兜底值。
 *
 * echarts 不认 `var(--x)`，只要具体色值，所以只能运行时从根元素读。
 * 这样主题换了配色图表跟着变，不用在每个图表里写死颜色。
 *
 * 独立导出而不是挂在返回值上：图表配置里要用它，
 * 而配置函数往往定义在 `const { cssVar } = useEchart(...)` 之前，
 * 走返回值解构会踩到「用在前、定义在后」的顺序问题。
 */
export const cssVar = (name: string, fallback: string): string => {
  if (typeof window === 'undefined') return fallback
  const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim()
  return v || fallback
}

export function useEchart(
  getOption: () => EChartsOption,
  options: { notMerge?: boolean; autoResize?: boolean; autoRender?: boolean } = {}
) {
  const { notMerge = true, autoResize = true, autoRender = true } = options

  const chartEl: Ref<HTMLElement | undefined> = ref()
  const appStore = useAppStore()

  let chart: echarts.ECharts | null = null
  let ro: ResizeObserver | null = null
  let disposed = false

  /**
   * 重绘。
   *
   * 容器宽度为 0 时直接跳过 —— v-show 隐藏、父级 display:none、
   * 或者页面刚进来还没算好布局，这时候 init 会把画布尺寸算成 0，
   * 之后容器变宽画布也不会自己恢复，表现就是「图表区一片空白」。
   */
  const render = () => {
    const el = chartEl.value
    if (!el) return
    if (el.clientWidth === 0 || el.clientHeight === 0) return

    if (!chart) {
      chart = echarts.init(el)
    }
    chart.setOption(getOption(), notMerge)
  }

  const resize = () => {
    // 同上：容器 0 宽时 resize 会把画布算成 0，宁可不动
    if (chartEl.value && chartEl.value.clientWidth > 0) {
      chart?.resize()
    }
  }

  const destroy = () => {
    disposed = true
    window.removeEventListener('resize', resize)
    if (ro) {
      ro.disconnect()
      ro = null
    }
    if (chart) {
      chart.dispose()
      chart = null
    }
  }

  onMounted(() => {
    /*
     * autoRender=false 用于「数据驱动」的图表：
     * 页面挂载时数据还没回来，这时候画一次是空图，白建实例。
     * 这类场景自己在数据到位后调 render()。
     */
    if (autoRender) render()
    if (!autoResize) return

    window.addEventListener('resize', resize)

    /*
     * 必须同时监听容器自身尺寸。
     * 只监听 window 的话，侧栏折叠、抽屉展开、v-show 切换这些
     * 「容器变了但窗口没变」的场景都不会重绘，图表会保持旧尺寸被拉变形。
     *
     * 注意这里要判 `!chart` 先补 init：
     * 组件挂载时如果父容器还没算好布局（flex 并排、tab 未激活、卡片动画中），
     * 宽度是 0，render() 会主动跳过不初始化；等容器有宽度了这个回调才会来，
     * 此时只 resize 是没有实例可 resize 的 —— 必须补一次 render，否则永远白着。
     */
    if (typeof ResizeObserver !== 'undefined' && chartEl.value) {
      ro = new ResizeObserver(() => {
        if (disposed) return
        if (!chart) render()
        else resize()
      })
      ro.observe(chartEl.value)
    }
  })

  onBeforeUnmount(destroy)

  /*
   * 主题切换后重绘：图表颜色是运行时从 CSS 变量读的绝对值，
   * 主题换了下一次 render 才能拿到新值。不重绘就会「界面变深色了、图表还是浅色配色」。
   */
  watch(
    () => appStore.getIsDark,
    () => {
      if (disposed) return
      // 等一拍再读 CSS 变量，确保 html.dark 已经生效、变量已是新值
      requestAnimationFrame(() => render())
    }
  )

  return { chartEl, render, resize }
}
