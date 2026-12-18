<template>
  <div class="donut" :style="{ height }">
    <div ref="chartEl" class="donut__chart"></div>
    <!-- 环心总数：一眼看到「一共多少单」，不用把图例里的数字加一遍 -->
    <div class="donut__center">
      <div class="donut__total">{{ totalText }}</div>
      <div class="donut__unit">{{ unit }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, watch } from 'vue'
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
  }>(),
  {
    height: '260px',
    unit: '工单',
    valueFormat: 'count'
  }
)

/** 与 TrendChart 同一套主色（#2157ac 系），两页并排放不会像两个产品 */
const COLORS = ['#2157ac', '#f56c6c', '#67c23a', '#e6a23c', '#0ea5e9', '#8b5cf6', '#94a3b8']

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
        textStyle: { color: cssVar('--el-text-color-regular', '#606266'), fontSize: 12 }
      },
      series: [
        {
          type: 'pie',
          radius: ['46%', '68%'],
          center: ['34%', '50%'],
          avoidLabelOverlap: true,
          itemStyle: { borderColor: cssVar('--el-bg-color', '#ffffff'), borderWidth: 2 },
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

watch(
  () => props.data,
  () => render(),
  { deep: true }
)
</script>

<style lang="scss" scoped>
.donut {
  position: relative;
  width: 100%;

  &__chart {
    width: 100%;
    height: 100%;
  }

  /* 与 echarts 里 center: ['34%', '50%'] 对齐，环心文字才落在环中间 */
  &__center {
    position: absolute;
    top: 50%;
    left: 34%;
    pointer-events: none;
    text-align: center;
    transform: translate(-50%, -50%);
  }

  &__total {
    font-size: 20px;
    font-weight: 700;
    line-height: 1.2;
    color: var(--el-text-color-primary, #303133);
    font-variant-numeric: tabular-nums;
  }

  &__unit {
    margin-top: 4px;
    font-size: 12px;
    color: var(--el-text-color-secondary, #909399);
  }
}
</style>
