<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="proj-page">
    <!-- ============ 顶部：项目选择 ============ -->
    <ContentWrap>
      <div class="proj-head">
        <div class="proj-head__left">
          <el-select
            v-model="projectId"
            filterable
            placeholder="选择要查看的项目"
            class="!w-280px"
            @change="loadDashboard"
          >
            <el-option v-for="item in projectOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
          <template v-if="project">
            <el-tag :type="statusMeta.type" effect="light" round>{{ statusMeta.label }}</el-tag>
            <span class="proj-head__addr">
              <Icon icon="ep:location" class="mr-4px" />{{ project.address || '未填施工地址' }}
            </span>
            <span v-if="project.projectNo" class="proj-head__no">{{ project.projectNo }}</span>
          </template>
        </div>
        <el-button :loading="loading" @click="loadDashboard">
          <Icon icon="ep:refresh" class="mr-5px" /> 刷新
        </el-button>
      </div>
    </ContentWrap>

    <!-- 项目不存在 / 无权访问 -->
    <ContentWrap v-if="!loading && !project">
      <el-empty :description="emptyText" />
    </ContentWrap>

    <template v-else>
      <!-- ============ 一、KPI ============ -->
      <div v-loading="loading" class="kpi-row">
        <KpiCard
          label="空间数"
          icon="ep:house"
          :value="kpi.spaceCount ?? 0"
          :hint="`其中 ${kpi.spaceWithoutInstance ?? 0} 个空间还没装 HA`"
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
          hint="挂在本项目及其空间下 HA 的实体"
        />
        <KpiCard label="在线设备" icon="ep:connection" :value="kpi.deviceOnline ?? 0" hint="available = true 的实体" />
        <KpiCard
          label="设备在线率"
          icon="ep:data-line"
          :value="rateText"
          suffix="%"
          :tone="rateTone"
          hint="在线 / 总数，低于 50% 标橙"
        />
        <KpiCard
          label="未挂实例空间"
          icon="ep:warning"
          :value="kpi.spaceWithoutInstance ?? 0"
          :tone="(kpi.spaceWithoutInstance ?? 0) > 0 ? 'warn' : 'default'"
          hint="没有任何 HA 直接挂在这些空间上"
        />
      </div>

      <!-- ============ 二、空间分布 ============ -->
      <ContentWrap class="block">
        <div class="block__head">
          <span class="block__title">空间分布</span>
          <span class="block__hint">
            按空间树层级展示；设备数含下级空间汇总，实例数只统计直接挂在该空间上的
          </span>
        </div>
        <el-table
          v-loading="loading"
          :data="spaceStats"
          row-key="spaceId"
          class="saas-table"
          empty-text="这个项目还没有建空间"
        >
          <el-table-column label="空间" min-width="240">
            <template #default="{ row }">
              <span class="space-name" :style="{ paddingLeft: `${(row.level - 1) * 16}px` }">
                <Icon
                  :icon="row.level > 1 ? 'ep:sort' : 'ep:folder'"
                  class="space-name__icon"
                  :class="{ 'is-leaf': row.spaceType === 4 }"
                />
                {{ row.spaceName }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain" :type="row.spaceType === 4 ? 'primary' : 'info'">
                {{ spaceTypeLabel(row.spaceType) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="实例数" width="90" align="center">
            <template #default="{ row }">
              <span :class="{ 'is-zero': !row.instanceCount }">{{ row.instanceCount }}</span>
            </template>
          </el-table-column>
          <el-table-column label="设备数" width="90" align="center">
            <template #default="{ row }">
              <span class="num">{{ row.deviceCount }}</span>
            </template>
          </el-table-column>
          <el-table-column label="在线数" width="90" align="center">
            <template #default="{ row }">
              <span class="num">{{ row.deviceOnline }}</span>
            </template>
          </el-table-column>
          <el-table-column label="在线率" min-width="180">
            <template #default="{ row }">
              <div v-if="row.deviceCount > 0" class="rate-cell">
                <el-progress
                  :percentage="rateOf(row.deviceOnline, row.deviceCount)"
                  :stroke-width="6"
                  :color="progressColor(rateOf(row.deviceOnline, row.deviceCount))"
                  :show-text="false"
                  class="rate-cell__bar"
                />
                <span class="rate-cell__text">{{ rateOf(row.deviceOnline, row.deviceCount) }}%</span>
              </div>
              <span v-else class="is-zero">—</span>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
      </ContentWrap>

      <!-- ============ 三、类型分布 + 离线设备 ============ -->
      <div class="grid-row">
        <ContentWrap class="block">
          <div class="block__head">
            <span class="block__title">设备类型分布</span>
            <span class="block__hint">悬停看在线数</span>
          </div>
          <el-empty v-if="!loading && domainStats.length === 0" :image-size="80" description="还没有设备" />
          <div v-show="domainStats.length > 0" ref="domainChartRef" class="chart-box" />
        </ContentWrap>

        <ContentWrap class="block">
          <div class="block__head">
            <span class="block__title">离线设备</span>
            <span class="block__hint">
              available = false，最多 20 条
              <el-button link type="primary" class="ml-8px" @click="goDevicePage">
                去设备页看<Icon icon="ep:arrow-right" class="ml-2px" />
              </el-button>
            </span>
          </div>
          <el-table
            v-loading="loading"
            :data="deviceWarnings"
            class="saas-table"
            empty-text="没有离线设备，或者最近一次同步还没跑过"
          >
            <el-table-column label="设备" min-width="200">
              <template #default="{ row }">
                <div class="cell-main">{{ row.friendlyName || '未命名实体' }}</div>
                <div class="cell-sub">{{ row.entityId }}</div>
              </template>
            </el-table-column>
            <el-table-column label="类型" width="100" align="center">
              <template #default="{ row }">
                <span class="cell-sub">{{ domainLabel(row.domain) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="所属实例" min-width="140">
              <template #default="{ row }">
                <span class="cell-sub">{{ row.instanceName || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="110" align="center">
              <template #default="{ row }">
                <el-tag size="small" type="danger" effect="light">{{ row.state || 'unavailable' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最后同步" width="150" align="center">
              <template #default="{ row }">
                <span class="cell-sub">
                  {{ row.lastSyncTime ? formatDate(row.lastSyncTime, 'YYYY-MM-DD HH:mm') : '从未同步' }}
                </span>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </ContentWrap>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getProjectPage, PROJECT_STATUS, type ProjectVO } from '@/api/saas/project'
import { domainLabel } from '@/api/saas/iot/device'
import {
  getProjectDashboard,
  spaceTypeLabel,
  type DashboardKpi,
  type DashboardProjectVO,
  type DeviceWarning,
  type DomainStat,
  type SpaceStat
} from '@/api/saas/iot/dashboard'
import KpiCard from './components/KpiCard.vue'

defineOptions({ name: 'SaasIotProjectDashboard' })

useTitle('项目看板')

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const projectId = ref<string | number | undefined>(undefined)
const projectOptions = ref<ProjectVO[]>([])
const dashboard = ref<DashboardProjectVO>()

const project = computed(() => dashboard.value?.project ?? null)
const kpi = computed<DashboardKpi>(() => dashboard.value?.kpi ?? {})
const spaceStats = computed<SpaceStat[]>(() => dashboard.value?.spaceStats ?? [])
const domainStats = computed<DomainStat[]>(() => dashboard.value?.domainStats ?? [])
const deviceWarnings = computed<DeviceWarning[]>(() => dashboard.value?.deviceWarnings ?? [])

const statusMeta = computed(
  () => PROJECT_STATUS[(project.value?.status ?? 1) as keyof typeof PROJECT_STATUS] || PROJECT_STATUS[1]
)

const rateText = computed(() => Number(kpi.value.deviceOnlineRate ?? 0).toFixed(1))
const rateTone = computed<'default' | 'warn' | 'danger'>(() => {
  const rate = Number(kpi.value.deviceOnlineRate ?? 0)
  if (rate < 20) return 'danger'
  if (rate < 50) return 'warn'
  return 'default'
})

/** 没有选到项目时的空状态文案：区分「一个项目都没有」和「这个项目看不到」 */
const emptyText = computed(() =>
  projectOptions.value.length === 0
    ? '还没有项目，先去「项目管理」建一个再回来看'
    : '项目不存在，或当前账号看不到这个项目'
)

/** 在线率，保留 1 位小数；分母 0 时给 0，进度条才不会算出 NaN */
const rateOf = (online: number, total: number) => {
  if (!total) return 0
  return Math.round((online * 1000) / total) / 10
}

const progressColor = (percentage: number) => {
  if (percentage < 20) return PALETTE['f56c6c']
  if (percentage < 50) return PALETTE['e6a23c']
  return PALETTE['2157ac']
}

// ============ 图表 ============

const domainChartRef = ref<HTMLDivElement>()
let domainChart: echarts.ECharts | null = null

const renderDomainChart = () => {
  const rows = domainStats.value
  if (!domainChartRef.value || rows.length === 0) return
  if (!domainChart) domainChart = echarts.init(domainChartRef.value)
  domainChart.setOption(
    {
      color: [PALETTE['2157ac'], PALETTE['79bbff'], PALETTE['36cfc9'], PALETTE['73d13d'], PALETTE['ffc53d'], PALETTE['ff9c6e'], PALETTE['f56c6c'], PALETTE['b37feb']],
      tooltip: {
        trigger: 'item',
        formatter: (params: any) => {
          const row = rows[params.dataIndex]
          if (!row) return ''
          const rate = row.count > 0 ? ((row.onlineCount * 100) / row.count).toFixed(1) : '0.0'
          return `${params.name}<br/>${row.count} 台 · 在线 ${row.onlineCount} 台（${rate}%）`
        }
      },
      legend: {
        type: 'scroll',
        bottom: 0,
        icon: 'circle',
        itemWidth: 8,
        itemHeight: 8,
        textStyle: { color: PALETTE['606266'], fontSize: 12 }
      },
      series: [
        {
          name: '设备类型',
          type: 'pie',
          radius: ['46%', '68%'],
          center: ['50%', '43%'],
          avoidLabelOverlap: true,
          itemStyle: { borderColor: PALETTE['ffffff'], borderWidth: 2 },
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

const resizeChart = () => domainChart?.resize()

// ============ 数据 ============

const loadProjects = async () => {
  // 项目模块没有 list-all-simple，只有分页接口（/saas/project/page）：
  // 下拉一次最多取 100 个项目，服务商同时在管的项目量级远小于这个数
  const data = await getProjectPage({ pageNo: 1, pageSize: 100 })
  projectOptions.value = data.list || []
}

const loadDashboard = async () => {
  if (!projectId.value) {
    dashboard.value = undefined
    return
  }
  loading.value = true
  try {
    dashboard.value = await getProjectDashboard(projectId.value)
    await nextTick()
    renderDomainChart()
  } finally {
    loading.value = false
  }
}

const goDevicePage = () => {
  router.push({ path: '/iot/device' })
}

onMounted(async () => {
  window.addEventListener('resize', resizeChart)
  loading.value = true
  try {
    await loadProjects()
    // 支持从别处带 ?projectId= 直接进来；没有就选第一个项目，别让页面一进来是空的
    // 雪花 id 是 19 位，超过 JS 安全整数，必须原样透传字符串，不能 Number()
    const fromQuery = route.query.projectId == null ? undefined : String(route.query.projectId)
    const exists = !!fromQuery && projectOptions.value.some((item) => String(item.id) === fromQuery)
    projectId.value = exists ? fromQuery : projectOptions.value[0]?.id
  } finally {
    loading.value = false
  }
  await loadDashboard()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeChart)
  domainChart?.dispose()
  domainChart = null
})
</script>

<style lang="scss" scoped>
.proj-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.proj-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;

  &__left {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
  }

  &__addr {
    display: inline-flex;
    align-items: center;
    font-size: 13px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__no {
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
    font-variant-numeric: tabular-nums;
  }
}

.kpi-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.grid-row {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 3fr);
  gap: 16px;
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

@media (max-width: 1200px) {
  .grid-row {
    grid-template-columns: minmax(0, 1fr);
  }
}

.block {
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 12px;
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
}

.chart-box {
  width: 100%;
  height: 300px;
}

.space-name {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--el-text-color-primary, var(--color-palette-303133));

  &__icon {
    font-size: 13px;
    color: var(--el-text-color-placeholder, var(--color-palette-c0c4cc));

    &.is-leaf {
      color: var(--el-color-primary, var(--color-palette-2157ac));
    }
  }
}

.rate-cell {
  display: flex;
  align-items: center;
  gap: 8px;

  &__bar {
    flex: 1;
    min-width: 60px;
  }

  &__text {
    flex: none;
    width: 44px;
    font-size: 12px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
    font-variant-numeric: tabular-nums;
    text-align: right;
  }
}

.num {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary, var(--color-palette-303133));
}

.is-zero {
  color: var(--el-text-color-placeholder, var(--color-palette-c0c4cc));
}

.cell-main {
  font-weight: 500;
  color: var(--el-text-color-primary, var(--color-palette-303133));
}

.cell-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
}

.ml-8px {
  margin-left: 8px;
}
</style>
