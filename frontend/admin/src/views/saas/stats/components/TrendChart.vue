<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div ref="chartEl" :style="{ width: '100%', height }"></div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { nextTick, onMounted, watch } from 'vue'
import * as echarts from 'echarts'
import { formatAmount, formatCount } from '@/utils/format'
import { useEchart, cssVar } from '@/hooks/web/useEchart'

/**
 * 通用趋势图（折线 / 柱状）
 *
 * 为什么抽成一个组件：工作台、采购统计、财务统计三页画的是同一张图
 * （横轴月份、纵轴金额、两三条线），各自写一份 setOption 会有三份
 * 大同小异的 60 行配置 —— 改配色要改三处，早晚会有一处忘了改。
 *
 * 刻意做得「土」：浅色后台、细线、不要渐变、不要动画特效。
 * 客户看的是数字，花哨的图只会让人怀疑数字是不是被美化过。
 */
defineOptions({ name: 'StatsTrendChart' })

const props = withDefaults(
  defineProps<{
    /** 横轴文案，如 ['5月','6月',...] */
    labels: string[]
    /** 系列；type 默认折线 */
    series: { name: string; data: number[]; color?: string; type?: 'line' | 'bar' }[]
    /** 高度，含单位 */
    height?: string
    /** 纵轴前缀（金额图一般留空，让刻度自己说） */
    valuePrefix?: string
    /** 是否允许点击数据点（下钻用；不传保持原行为） */
    clickable?: boolean
  }>(),
  {
    height: '280px',
    valuePrefix: '',
    clickable: false
  }
)

const emit = defineEmits<{
  (e: 'itemClick', payload: { name: string; dataIndex: number; seriesName: string; value: number }): void
}>()

/** 与 IoT 看板同一套主色：palette-2157ac 系 */
const DEFAULT_COLORS = [PALETTE['2157ac'], PALETTE['f56c6c'], PALETTE['67c23a'], PALETTE['e6a23c']]

/**
 * 图表配置。init / setOption / resize / dispose / 主题重绘都交给 useEchart，
 * 这里只算配置，主题色每次现读 CSS 变量。
 */
const buildOption = () => {
  const AXIS_COLOR = cssVar('--el-text-color-secondary', PALETTE['909399'])
  const SPLIT_COLOR = cssVar('--el-border-color-lighter', PALETTE['ebeef5'])
  const LEGEND_COLOR = cssVar('--el-text-color-regular', PALETTE['606266'])
  const AXIS_LINE = cssVar('--el-border-color-light', PALETTE['e4e7ed'])

  return {
      grid: { left: 8, right: 20, top: 44, bottom: 6, containLabel: true },
      legend: {
        top: 0,
        // scroll：窄容器下系列多时会显示翻页箭头，而不是把图例挤出画布压到 Y 轴刻度上
        type: 'scroll',
        icon: 'roundRect',
        itemWidth: 10,
        itemHeight: 10,
        itemGap: 16,
        textStyle: { color: LEGEND_COLOR, fontSize: 12 }
      },
      tooltip: {
        trigger: 'axis',
        valueFormatter: (value: any) =>
          props.valuePrefix +
          formatAmount(value)
      },
      xAxis: {
        type: 'category',
        boundaryGap: props.series.some((item) => item.type === 'bar'),
        data: props.labels,
        axisLine: { lineStyle: { color: AXIS_LINE } },
        axisTick: { show: false },
        // interval: 0 —— 月份标签全部显示。默认会在窄宽度下自动隔一个藏一个，
        // 六个月的图只剩「5月 7月 9月」，客户会以为数据缺了。
        axisLabel: { color: AXIS_COLOR, interval: 0, hideOverlap: true }
      },
      yAxis: {
        type: 'value',
        /*
         * minInterval: 1 —— 刻度间隔至少为 1。
         *
         * 不设的话数据范围小时 echarts 会按 0.5 分级，而 formatCount 是取整的，
         * 0.5 显示成 1、1.5 显示成 2，刻度就变成「3 3 2 2 1 1 0」这种重复串，
         * 看着像数据出错。强制整数间隔后是干净的「0 1 2 3」。
         */
        minInterval: 1,
        axisLabel: {
          color: AXIS_COLOR,
          formatter: (value: number) => formatCount(value)
        },
        splitLine: { lineStyle: { color: SPLIT_COLOR, type: 'dashed' } }
      },
      series: props.series.map((item, index) => ({
        name: item.name,
        type: item.type || 'line',
        smooth: true,
        showSymbol: false,
        barWidth: 14,
        itemStyle: { color: item.color || DEFAULT_COLORS[index % DEFAULT_COLORS.length] },
        areaStyle: item.type === 'bar' ? undefined : { opacity: 0.08 },
        data: item.data
      }))
  }
}

/** 容器 0 宽保护、ResizeObserver 补 init、主题切换重绘、dispose 都在 useEchart 里 */
const { chartEl, render } = useEchart(buildOption)

/** 给当前 echarts 实例挂一次点击回调；render 不会重建实例，重复挂前先 off */
const bindClick = () => {
  if (!props.clickable || !chartEl.value) return
  const chart = echarts.getInstanceByDom(chartEl.value)
  if (!chart) return
  chart.off('click')
  chart.on('click', (params: any) => {
    emit('itemClick', {
      name: String(params?.name ?? ''),
      dataIndex: Number(params?.dataIndex ?? 0),
      seriesName: String(params?.seriesName ?? ''),
      value: Number(params?.value ?? 0)
    })
  })
}

watch(
  () => [props.labels, props.series],
  async () => {
    render()
    await nextTick()
    bindClick()
  },
  { deep: true }
)

onMounted(async () => {
  await nextTick()
  bindClick()
})
</script>
