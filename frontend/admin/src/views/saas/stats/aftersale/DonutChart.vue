<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="donut" :style="{ height }">
    <div ref="chartEl" class="donut__chart" style="width: 100%; height: 100%"></div>
    <!-- 环心总数：一眼看到「一共多少单」，不用把图例里的数字加一遍 -->
    <div class="donut__center">
      <div class="donut__total">{{ totalText }}</div>
      <div class="donut__unit">{{ unit }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, nextTick, onMounted, watch } from 'vue'
import * as echarts from 'echarts'
import { formatAmount } from '@/utils/format'
import { useEchart, cssVar } from '@/hooks/web/useEchart'

/**
 * 环形图（售后统计 · 类型分布专用）
 *
 * 为什么不复用 stats/components/TrendChart.vue：那个组件是「横轴 + 若干数值序列」的
 * 折线/柱状封装，环形图既没有横轴也没有序列，硬塞进去要给它加一个 type='pie' 分支
 * 和三套互斥的 props —— 改坏的代价是采购 / 库存 / 财务三页一起变色。
 * 这里单独一份实现，只服务一个页面。
 *
 * 和图例同样「土」：浅色、细环、不放动画特效。环心的总数用 DOM 叠上去而不是
 * echarts 的 graphic：graphic 的配置结构在不同版本间改过，纯 CSS 定位更稳。
 */
defineOptions({ name: 'StatsDonutChart' })

const props = withDefaults(
  defineProps<{
    /** 每一项：名称 + 数值 */
    data: { name: string; value: number }[]
    /** 高度，含单位 */
    height?: string
    /**
     * 环心单位
     *
     * 默认「工单」是售后页原来的行为；工作台的「品类销售占比」传「销售额」。
     * 加这两个 prop 而不是复制一个组件：环形图的 80 行配置完全相同，
     * 复制一份之后改配色要改两处，迟早有一处忘了改。
     */
    unit?: string
    /** 数值格式：count 整数（工单数）/ money 两位小数带千分位（金额） */
    valueFormat?: 'count' | 'money'
    /** 是否允许点击扇区（下钻用；不传保持原行为） */
    clickable?: boolean
  }>(),
  {
    height: '260px',
    unit: '工单',
    valueFormat: 'count',
    clickable: false
  }
)

const emit = defineEmits<{
  (e: 'itemClick', payload: { name: string; value: number }): void
}>()

/** 与 TrendChart 同一套主色（palette-2157ac 系），两页并排放不会像两个产品 */
const COLORS = [PALETTE['2157ac'], PALETTE['f56c6c'], PALETTE['67c23a'], PALETTE['e6a23c'], PALETTE['0ea5e9'], PALETTE['8b5cf6'], PALETTE['94a3b8']]

const total = computed(() =>
  (props.data || []).reduce((sum, item) => sum + Number(item.value ?? 0), 0)
)

/** 环心总数：金额要带千分位和两位小数，工单数只要整数 */
const totalText = computed(() =>
  props.valueFormat === 'money'
    ? formatAmount(total.value)
    : String(total.value)
)

/**
 * 图表配置。
 * 只负责「算配置」，init / setOption / resize / dispose 都交给 useEchart。
 * 主题色每次渲染时现读 CSS 变量，所以切换主题后重绘就能拿到新值。
 */
const buildOption = () => ({
      color: COLORS,
      tooltip: {
        trigger: 'item',
        // 单位跟着 valueFormat 走：金额图写「128000.00 单」就闹笑话了
        formatter: (params: any) =>
          `${params.name}：${
            props.valueFormat === 'money'
              ? '¥' +
                formatAmount(params.value)
              : Number(params.value ?? 0) + ' 单'
          }（${params.percent}%）`
      },
      legend: {
        type: 'scroll',
        orient: 'vertical',
        right: 4,
        top: 'middle',
        itemWidth: 10,
        itemHeight: 10,
        itemGap: 12,
        icon: 'roundRect',
        textStyle: { color: cssVar('--el-text-color-regular', PALETTE['606266']), fontSize: 12 }
      },
      series: [
        {
          type: 'pie',
          radius: ['46%', '68%'],
          center: ['34%', '50%'],
          avoidLabelOverlap: true,
          itemStyle: { borderColor: cssVar('--el-bg-color', PALETTE['ffffff']), borderWidth: 2 },
          label: { show: false },
          labelLine: { show: false },
          data: (props.data || []).map((item) => ({
            name: item.name,
            value: Number(item.value ?? 0)
          }))
        }
      ]
})

/**
 * init / setOption / resize / dispose / 主题切换重绘 全部交给 useEchart。
 * 这里只留「数据变了就重绘」这一条业务逻辑。
 */
const { chartEl, render } = useEchart(buildOption)

/** 给当前 echarts 实例挂一次点击回调；render 不重建实例，重复挂前先 off */
const bindClick = () => {
  if (!props.clickable || !chartEl.value) return
  const chart = echarts.getInstanceByDom(chartEl.value)
  if (!chart) return
  chart.off('click')
  chart.on('click', (params: any) => {
    emit('itemClick', { name: String(params?.name ?? ''), value: Number(params?.value ?? 0) })
  })
}

watch(
  () => props.data,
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

<style scoped>
.donut {
  position: relative;
  width: 100%;
}

.donut__chart {
  width: 100%;
  height: 100%;
}

.donut__center {
  position: absolute;
  left: 34%;
  top: 50%;
  transform: translate(-50%, -50%);
  text-align: center;
  pointer-events: none;
}

.donut__total {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}

.donut__unit {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-secondary, var(--el-text-color-secondary));
}
</style>
