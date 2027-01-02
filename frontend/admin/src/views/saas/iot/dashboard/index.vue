<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="dash-page">
    <!-- ============ 顶部说明 ============ -->
    <div class="dash-head">
      <div class="dash-head__text">
        设备数据来自各 HA 的最后一次同步快照，不是实时状态
        <span class="dash-head__sub">
          「在线」指 available = true，门店断电后要等下一次同步/刷新才会变
        </span>
      </div>
      <el-button :loading="loading" @click="loadData">
        <Icon icon="ep:refresh" class="mr-5px" /> 刷新
      </el-button>
    </div>

    <!-- ============ 模拟数据提示 ============ -->
    <!-- 生产上唯一启用的实例是 virtual://ha-local（内置模拟器）。不标出来，
         客户会把「35 台设备全部在线」当成自己家的真实设备状态。 -->
    <el-alert
      v-if="allVirtual"
      type="warning"
      :closable="false"
      show-icon
      title="当前为本地模拟数据"
    >
      <template #default>
        没有已启用的真实 HA 实例，页面上的设备数、在线率和各图表都来自内置模拟器，<b>不代表真实设备状态</b>。
        请到「HA 实例」页配置真实地址后再用于客户演示。
      </template>
    </el-alert>

    <!-- ============ 一、KPI ============ -->
    <div v-loading="loading" class="kpi-row">
      <KpiCard
        label="项目数"
        icon="ep:office-building"
        :value="kpi.projectCount ?? 0"
        hint="当前租户下在管的项目"
      />
      <KpiCard
        label="HA 实例"
        icon="ep:cpu"
        :value="`${kpi.instanceOnline ?? 0} / ${kpi.instanceCount ?? 0}`"
        :hint="`${kpi.instanceCount ?? 0} 台 HA，其中 ${kpi.instanceOnline ?? 0} 台在线`"
      />
      <KpiCard
        label="设备总数"
        icon="ep:monitor"
        :value="kpi.deviceCount ?? 0"
        hint="从各 HA 同步进本地库的实体数"
      />
      <KpiCard
        label="在线设备"
        icon="ep:connection"
        :value="kpi.deviceOnline ?? 0"
        hint="最近一次同步时不是 unavailable 的实体"
      />
      <KpiCard
        label="设备在线率"
        icon="ep:data-line"
        :value="rateText"
        suffix="%"
        :tone="rateTone"
        hint="在线 / 总数；门店断电属常态，低于 50% 才需要看一眼"
      />
      <KpiCard
        label="未关联产品"
        icon="ep:link"
        :value="kpi.unboundDeviceCount ?? 0"
        hint="还没挂到产品库，报价时这些设备用不上"
      />
    </div>

    <!-- ============ 二、图表 ============ -->
    <div class="chart-row">
      <ContentWrap class="chart-card">
        <div class="chart-card__head">
          <span class="chart-card__title">各项目设备数</span>
          <span class="chart-card__hint">按设备数倒序，深色为在线</span>
        </div>
        <div v-loading="loading" class="chart-card__body">
          <el-empty
            v-if="!loading && projectStats.length === 0"
            :image-size="80"
            description="还没有项目挂上设备"
          />
          <!-- 高度按项目数动态撑开（projectChartHeight）：
               固定 320px 装 15 个项目时，每个类目分不到 20px，Y 轴标签会叠成一团。
               v-if 而不是 v-show：隐藏容器上 echarts 量到宽度 0，恢复后不会自己重算。 -->
          <div
            v-if="projectStats.length > 0"
            ref="projectChartRef"
            class="chart-box"
            :style="{ height: projectChartHeight }"
          />
        </div>
      </ContentWrap>

      <ContentWrap class="chart-card">
        <div class="chart-card__head">
          <span class="chart-card__title">设备类型分布</span>
          <span class="chart-card__hint">按 domain 分组</span>
        </div>
        <div v-loading="loading" class="chart-card__body">
          <el-empty
            v-if="!loading && domainStats.length === 0"
            :image-size="80"
            description="还没有同步到任何设备"
          />
          <div v-show="domainStats.length > 0" ref="domainChartRef" class="chart-box" />
        </div>
      </ContentWrap>
    </div>

    <!-- ============ 三、实例异常提醒 ============ -->
    <div v-if="instanceWarnings.length > 0" class="warn-bar">
      <Icon icon="ep:warning-filled" class="warn-bar__icon" />
      <div class="warn-bar__body">
        <div class="warn-bar__title">
          有 {{ instanceWarnings.length }} 台 HA 实例不在线，这些实例下的设备数据可能已经过时
        </div>
        <div v-for="item in instanceWarnings" :key="item.instanceId" class="warn-bar__item">
          <el-tag :type="statusOf(item.status).type" size="small" effect="light" round>
            {{ statusOf(item.status).label }}
          </el-tag>
          <span class="warn-bar__name">{{ item.name }}</span>
          <span class="warn-bar__error">{{ item.lastError || '没有记录失败原因' }}</span>
          <span class="warn-bar__time">
            {{ item.lastHeartbeat ? formatDate(item.lastHeartbeat, 'YYYY-MM-DD HH:mm') : '从未成功' }}
          </span>
        </div>
      </div>
    </div>

    <!-- ============ 四、设备入库趋势 ============ -->
    <ContentWrap class="chart-card">
      <div class="chart-card__head">
        <span class="chart-card__title">设备入库趋势</span>
        <div class="chart-card__tools">
          <span class="chart-card__hint">只有「新增 + 总量」是真实数据，历史在线率未采集</span>
          <el-radio-group v-model="trendDays" size="small" @change="loadTrend">
            <el-radio-button :value="7">7 天</el-radio-button>
            <el-radio-button :value="14">14 天</el-radio-button>
            <el-radio-button :value="30">30 天</el-radio-button>
          </el-radio-group>
        </div>
      </div>
      <div v-loading="trendLoading" class="chart-card__body">
        <el-empty v-if="!trendLoading && trendPoints.length === 0" :image-size="80" description="暂无趋势数据" />
        <div v-show="trendPoints.length > 0" ref="trendChartRef" class="chart-box chart-box--sm" />
        <div v-if="trendNote" class="chart-card__note">{{ trendNote }}</div>
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { domainLabel } from '@/api/saas/iot/device'
import { getInstanceSimpleList, INSTANCE_STATUS } from '@/api/saas/iot/instance'
import { hasPermission } from '@/directives/permission/hasPermi'
import {
  getDashboardOverview,
  getDashboardTrend,
  type DashboardKpi,
  type DashboardOverviewVO,
  type DomainStat,
  type InstanceWarning,
  type ProjectStat,
  type TrendPoint
} from '@/api/saas/iot/dashboard'
import KpiCard from './components/KpiCard.vue'

defineOptions({ name: 'SaasIotDashboard' })

useTitle('数据看板')

const loading = ref(true)
const overview = ref<DashboardOverviewVO>()

const projectStats = computed<ProjectStat[]>(() => overview.value?.projectStats ?? [])

/**
 * 看板只放 Top 12，长尾聚合成「其他 N 个项目」。
 *
 * 为什么不在看板上列全：实测 32 个项目时，Y 轴挤成一条黑带，
 * 而且项目名普遍是「验证用项目·大锅小区调研…」这类同前缀长名，
 * 截断后每一行长得一样，读者根本分不出谁是谁 —— 那已经不是看板了。
 * 想看完整明细去「项目看板」页，那里是逐项目的。
 */
const TOP_PROJECT_N = 12
const projectChartRows = computed<ProjectStat[]>(() => {
  const all = projectStats.value
  if (all.length <= TOP_PROJECT_N + 1) return all
  const top = all.slice(0, TOP_PROJECT_N)
  const rest = all.slice(TOP_PROJECT_N)
  const sum = (pick: (r: ProjectStat) => number) => rest.reduce((acc, r) => acc + (pick(r) || 0), 0)
  return [
    ...top,
    {
      projectId: -1,
      projectName: `其他 ${rest.length} 个项目`,
      instanceCount: sum((r) => r.instanceCount),
      instanceOnline: sum((r) => r.instanceOnline),
      deviceCount: sum((r) => r.deviceCount),
      deviceOnline: sum((r) => r.deviceOnline),
      spaceCount: sum((r) => r.spaceCount)
    }
  ]
})
const domainStats = computed<DomainStat[]>(() => overview.value?.domainStats ?? [])
const instanceWarnings = computed<InstanceWarning[]>(() => overview.value?.instanceWarnings ?? [])
const kpi = computed<DashboardKpi>(() => overview.value?.kpi ?? {})

const rateText = computed(() => Number(kpi.value.deviceOnlineRate ?? 0).toFixed(1))
/** 低于 20% 标红、低于 50% 标橙；门店断电是常态，不做过度的红黄绿 */
const rateTone = computed<'default' | 'warn' | 'danger'>(() => {
  const rate = Number(kpi.value.deviceOnlineRate ?? 0)
  if (rate < 20) return 'danger'
  if (rate < 50) return 'warn'
  return 'default'
})

const statusOf = (status?: number) =>
  INSTANCE_STATUS[(status ?? 0) as keyof typeof INSTANCE_STATUS] || INSTANCE_STATUS[0]

// ============ 模拟数据标识 ============

/**
 * 看板接口不返回 baseUrl，所以单独拉一次实例精简列表，只为判断「是不是全在跑模拟器」。
 * 没 saas:iot:instance:query 权限时不能发请求（403 会先弹红条），此时按「无法判断」处理，
 * 宁可不提示也不误报 —— 只有看板权限的角色看不到实例配置，也没法自己纠正这个判断。
 */
const canQueryInstance = hasPermission(['saas:iot:instance:query'])
const instanceList = ref<any[]>([])
/** 清单真的拿到了才算数：请求失败时不能把「空列表」当成「没有真实实例」 */
const instanceLoaded = ref(false)

const allVirtual = computed(() => {
  if (!instanceLoaded.value) return false
  if (!instanceList.value.length) return true
  return instanceList.value.every((i: any) => String(i.baseUrl || '').startsWith('virtual://'))
})

const loadInstances = async () => {
  if (!canQueryInstance) return
  try {
    instanceList.value = (await getInstanceSimpleList()) || []
    instanceLoaded.value = true
  } catch (e) {
    instanceList.value = []
  }
}

// ============ 图表 ============

const projectChartRef = ref<HTMLDivElement>()
const domainChartRef = ref<HTMLDivElement>()
const trendChartRef = ref<HTMLDivElement>()

let projectChart: echarts.ECharts | null = null
let domainChart: echarts.ECharts | null = null
let trendChart: echarts.ECharts | null = null

/**
 * 主题色：每次渲染前从 CSS 变量读当前主题的值。
 *
 * 原来写死 AXIS_COLOR='palette-909399' / SPLIT_COLOR='palette-f0f2f5'：
 * 浅色下没问题，深色下 palette-f0f2f5 的虚线在近黑底上接近纯白，像划痕；
 * 轴标签的 palette-909399 也偏暗。echarts 不认 `var(--x)`，只能运行时取。
 */
const cssVar = (name: string, fallback: string) => {
  if (typeof window === 'undefined') return fallback
  const v = getComputedStyle(document.documentElement).getPropertyValue(name).trim()
  return v || fallback
}
let AXIS_COLOR = PALETTE['909399']
let SPLIT_COLOR = PALETTE['f0f2f5']
let AXIS_LINE = PALETTE['e4e7ed']
let LEGEND_COLOR = PALETTE['606266']
const refreshThemeColors = () => {
  AXIS_COLOR = cssVar('--el-text-color-secondary', PALETTE['909399'])
  SPLIT_COLOR = cssVar('--el-border-color-lighter', PALETTE['f0f2f5'])
  AXIS_LINE = cssVar('--el-border-color-light', PALETTE['e4e7ed'])
  LEGEND_COLOR = cssVar('--el-text-color-regular', PALETTE['606266'])
}

/**
 * 项目条形图的高度：按项目数撑开。
 *
 * 原来固定 320px，15 个项目时每个类目分不到 20px，Y 轴标签叠成一团黑条。
 * 每个项目给 30px（条形 14px + 上下留白），再留 40px 给坐标轴。
 * 上限 34 个项目：再多就不是「看板」而是「明细表」了，应去项目看板页看。
 */
const projectChartHeight = computed(() => {
  const n = projectChartRows.value.length || 1
  // 每项 34px：条形 18px + 上下各 8px 留白，13px 字体不会碰到相邻行
  return `${Math.max(320, n * 34 + 40)}px`
})
/** 主色 palette-2157ac 系，浅色后台不用深色大屏配色 */
const PRIMARY = PALETTE['2157ac']
const PRIMARY_LIGHT = PALETTE['c6e2ff']

const renderProjectChart = () => {
  refreshThemeColors()
  const rows = projectChartRows.value
  if (!projectChartRef.value || rows.length === 0) return
  if (!projectChart) projectChart = echarts.init(projectChartRef.value)
  // 横向柱状图的类目轴是从下往上画的，反一下才能让设备最多的项目排在最上面
  const ordered = [...rows].reverse()
  projectChart.setOption(
    {
      grid: { left: 8, right: 56, top: 8, bottom: 8, containLabel: true },
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (params: any) => {
          const list = Array.isArray(params) ? params : [params]
          const row = ordered[list[0]?.dataIndex ?? 0]
          if (!row) return ''
          const rate = row.deviceCount > 0 ? ((row.deviceOnline * 100) / row.deviceCount).toFixed(1) : '0.0'
          return `${row.projectName}<br/>设备 ${row.deviceCount} 台 · 在线 ${row.deviceOnline} 台（${rate}%）<br/>HA 实例 ${row.instanceOnline}/${row.instanceCount} 台在线`
        }
      },
      xAxis: {
        type: 'value',
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: AXIS_COLOR },
        splitLine: { lineStyle: { color: SPLIT_COLOR, type: 'dashed' } }
      },
      yAxis: {
        type: 'category',
        data: ordered.map((item) => item.projectName),
        axisLine: { show: false },
        axisTick: { show: false },
        // 宽度放到 150：项目名常见「XX项目·小区名」，120 会把小区名截掉；
        // 更长的仍截断，完整名在 tooltip 里
        axisLabel: { color: AXIS_COLOR, width: 150, overflow: 'truncate' }
      },
      series: [
        {
          name: '在线',
          type: 'bar',
          stack: 'device',
          barWidth: 14,
          itemStyle: { color: PRIMARY, borderRadius: [3, 0, 0, 3] },
          data: ordered.map((item) => item.deviceOnline)
        },
        {
          name: '离线',
          type: 'bar',
          stack: 'device',
          barWidth: 14,
          itemStyle: { color: PRIMARY_LIGHT, borderRadius: [0, 3, 3, 0] },
          label: {
            show: true,
            position: 'right',
            color: AXIS_COLOR,
            fontSize: 12,
            formatter: (params: any) => `${ordered[params.dataIndex]?.deviceCount ?? 0}`
          },
          data: ordered.map((item) => Math.max(item.deviceCount - item.deviceOnline, 0))
        }
      ]
    },
    true
  )
}

const renderDomainChart = () => {
  refreshThemeColors()
  const rows = domainStats.value
  if (!domainChartRef.value || rows.length === 0) return
  if (!domainChart) domainChart = echarts.init(domainChartRef.value)
  domainChart.setOption(
    {
      color: [
        PALETTE['2157ac'],
        PALETTE['79bbff'],
        PALETTE['36cfc9'],
        PALETTE['73d13d'],
        PALETTE['ffc53d'],
        PALETTE['ff9c6e'],
        PALETTE['f56c6c'],
        PALETTE['b37feb'],
        PALETTE['8c8c8c'],
        PALETTE['a0cfff']
      ],
      tooltip: {
        trigger: 'item',
        formatter: (params: any) => `${params.name}<br/>${params.value} 台（${params.percent}%）`
      },
      legend: {
        type: 'scroll',
        bottom: 0,
        icon: 'circle',
        itemWidth: 8,
        itemHeight: 8,
        textStyle: { color: LEGEND_COLOR, fontSize: 12 }
      },
      series: [
        {
          name: '设备类型',
          type: 'pie',
          radius: ['46%', '68%'],
          center: ['50%', '43%'],
          avoidLabelOverlap: true,
          // 描边用卡片底色：写死 palette-ffffff 时深色主题下扇区之间是亮白缝隙
          itemStyle: { borderColor: cssVar('--el-bg-color', PALETTE['ffffff']), borderWidth: 2 },
          label: { show: false },
          labelLine: { show: false },
          emphasis: {
            label: { show: true, fontSize: 13, fontWeight: 600, formatter: '{b}\n{d}%' }
          },
          data: rows.map((item) => ({ name: domainLabel(item.domain), value: item.count }))
        }
      ]
    },
    true
  )
}

// ============ 趋势 ============

const trendDays = ref(7)
const trendLoading = ref(false)
const trendPoints = ref<TrendPoint[]>([])
const trendNote = ref('')

const loadTrend = async () => {
  trendLoading.value = true
  try {
    const data = await getDashboardTrend(trendDays.value)
    trendPoints.value = data.points || []
    trendNote.value = data.note || ''
    await nextTick()
    renderTrendChart()
  } finally {
    trendLoading.value = false
  }
}

const renderTrendChart = () => {
  refreshThemeColors()
  const points = trendPoints.value
  if (!trendChartRef.value || points.length === 0) return
  if (!trendChart) trendChart = echarts.init(trendChartRef.value)
  trendChart.setOption(
    {
      grid: { left: 8, right: 8, top: 44, bottom: 8, containLabel: true },
      legend: {
        top: 0,
        icon: 'roundRect',
        itemWidth: 10,
        itemHeight: 10,
        textStyle: { color: LEGEND_COLOR, fontSize: 12 }
      },
      tooltip: { trigger: 'axis' },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        data: points.map((item) => (item.statDate || '').slice(5)),
        axisLine: { lineStyle: { color: AXIS_LINE } },
        axisTick: { show: false },
        axisLabel: { color: AXIS_COLOR }
      },
      yAxis: [
        {
          type: 'value',
          name: '总量',
          nameTextStyle: { color: AXIS_COLOR, fontSize: 12 },
          axisLabel: { color: AXIS_COLOR },
          splitLine: { lineStyle: { color: SPLIT_COLOR, type: 'dashed' } }
        },
        {
          type: 'value',
          name: '新增',
          nameTextStyle: { color: AXIS_COLOR, fontSize: 12 },
          axisLabel: { color: AXIS_COLOR },
          splitLine: { show: false }
        }
      ],
      series: [
        {
          name: '设备总量',
          type: 'line',
          smooth: true,
          showSymbol: false,
          itemStyle: { color: PRIMARY },
          areaStyle: { color: PRIMARY, opacity: 0.12 },
          data: points.map((item) => item.totalDeviceCount)
        },
        {
          name: '当日新增',
          type: 'bar',
          yAxisIndex: 1,
          barWidth: 10,
          itemStyle: { color: PRIMARY_LIGHT, borderRadius: [2, 2, 0, 0] },
          data: points.map((item) => item.newDeviceCount)
        }
      ]
    },
    true
  )
}

// ============ 生命周期 ============

const resizeCharts = () => {
  projectChart?.resize()
  domainChart?.resize()
  trendChart?.resize()
}

const loadData = async () => {
  loading.value = true
  try {
    overview.value = await getDashboardOverview()
    await nextTick()
    renderProjectChart()
    renderDomainChart()
  } finally {
    loading.value = false
  }
}

/**
 * 容器尺寸监听
 *
 * 只监听 window.resize 不够：侧栏折叠、页面从 1 列变 2 列、tab 切换回来，
 * 这些场景窗口尺寸没变但图表容器变了，不重绘就会保持旧宽度被拉变形。
 * 这里给三个图表容器各挂一个 ResizeObserver。
 */
let chartObserver: ResizeObserver | null = null

onMounted(async () => {
  window.addEventListener('resize', resizeCharts)
  if (typeof ResizeObserver !== 'undefined') {
    chartObserver = new ResizeObserver(() => resizeCharts())
    ;[projectChartRef.value, domainChartRef.value, trendChartRef.value].forEach((el) => {
      if (el) chartObserver?.observe(el)
    })
  }
  await loadData()
  await Promise.all([loadTrend(), loadInstances()])
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts)
  chartObserver?.disconnect()
  chartObserver = null
  projectChart?.dispose()
  domainChart?.dispose()
  trendChart?.dispose()
  projectChart = null
  domainChart = null
  trendChart = null
})
</script>

<style lang="scss" scoped>
.dash-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dash-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;

  &__text {
    font-size: 13px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__sub {
    margin-left: 8px;
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

.kpi-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.chart-row {
  display: grid;
  grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
  gap: 16px;
}

@media (max-width: 1200px) {
  .chart-row {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (min-width: 768px) {
  .kpi-row {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (min-width: 1400px) {
  .kpi-row {
    grid-template-columns: repeat(6, minmax(0, 1fr));
  }
}

.chart-card {
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 8px;
  }

  &__title {
    font-size: 15px;
    font-weight: 600;
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }

  &__tools {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  &__body {
    position: relative;
  }

  &__note {
    margin-top: 8px;
    font-size: 12px;
    line-height: 1.6;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

.chart-box {
  width: 100%;
  height: 320px;

  &--sm {
    height: 220px;
  }
}

.warn-bar {
  display: flex;
  gap: 12px;
  padding: 12px 16px;
  background: var(--el-color-warning-light-9, var(--color-palette-fdf6ec));
  border: 1px solid var(--el-color-warning-light-7, var(--color-palette-faecd8));
  border-radius: 8px;

  &__icon {
    flex: none;
    margin-top: 4px;
    font-size: 16px;
    color: var(--el-color-warning, var(--color-palette-e6a23c));
  }

  &__body {
    flex: 1;
    min-width: 0;
  }

  &__title {
    font-size: 13px;
    font-weight: 600;
    color: var(--el-color-warning-dark-2, var(--color-palette-b88230));
  }

  &__item {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-top: 8px;
    font-size: 12px;
    color: var(--el-text-color-regular, var(--color-palette-606266));
  }

  &__name {
    flex: none;
    max-width: 200px;
    overflow: hidden;
    font-weight: 500;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__error {
    flex: 1;
    min-width: 0;
    overflow: hidden;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__time {
    flex: none;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
    font-variant-numeric: tabular-nums;
  }
}
</style>
