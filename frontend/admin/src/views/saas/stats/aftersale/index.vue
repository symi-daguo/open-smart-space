<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="stats-page">
    <!-- 某一块接口挂了，其余板块照常显示；但必须说清楚哪块是空的，别让人当成 0 -->
    <el-alert
      v-if="failedBlocks.length"
      type="warning"
      :closable="false"
      show-icon
      :title="`部分数据加载失败：${failedBlocks.join('、')}，其余数据正常`"
    />

    <!-- ============ 筛选 ============ -->
    <ContentWrap>
      <el-form class="-mb-15px" :inline="true" label-width="76px">
        <el-form-item label="日期范围">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            :shortcuts="statsShortcuts"
            class="!w-260px"
            @change="loadData"
          />
        </el-form-item>
        <el-form-item label="门店">
          <el-select
            v-model="deptId"
            placeholder="全部门店"
            clearable
            class="!w-170px"
            @change="loadData"
          >
            <el-option
              v-for="item in deptOptions"
              :key="item.id"
              :label="item.level > 0 ? `　${item.name}` : item.name"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="售后类型">
          <el-select v-model="typeId" placeholder="全部类型" clearable class="!w-160px" @change="loadData">
            <el-option v-for="t in typeOptions" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="status" placeholder="全部状态" clearable class="!w-140px" @change="loadData">
            <el-option v-for="(v, k) in AFTERSALE_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button :loading="loading" @click="loadData">
            <Icon icon="ep:refresh" class="mr-5px" /> 刷新
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- ============ KPI ============ -->
    <div v-loading="loading" class="sum-row sum-row--five">
      <div class="sum">
        <div class="sum__label">工单总数</div>
        <div class="sum__value">{{ data.kpi.total }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">待处理</div>
        <div class="sum__value">{{ data.kpi.pending }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">处理中</div>
        <div class="sum__value">{{ data.kpi.processing }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">已完成</div>
        <div class="sum__value">{{ data.kpi.finished }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">超时未处理</div>
        <div class="sum__value" :class="{ 'is-warn': data.kpi.overdue > 0 }">{{ data.kpi.overdue }}</div>
      </div>
    </div>

    <!-- 口径必须写在页面上：这几个数是怎么算的，不能让用户猜 -->
    <div class="stats-note">
      口径说明：工单总数 / 待处理（待派单 + 待接收）/ 处理中（服务中）/ 已完成（已完成 + 已关单）
      按<b>建单时间</b>落在所选区间内统计，含已取消单（只在「工单总数」里）；
      这四张卡<b>不看「状态」筛选</b>（它们本身就是按状态拆分的）。
      <b>超时未处理 = 建单超过 {{ data.kpi.slaHours }} 小时仍未完成</b>（待派单 / 待接收 / 服务中），
      是<b>当前时点</b>的数字：<b>不受日期区间限制，也不看状态筛选</b>——它是一份待办，被筛选藏起来就没意义了；
      工单表没有 SLA 字段，这是固定口径。门店筛选取的是「工单所属客户的门店」（工单表本身没有门店字段），
      客户已删除的工单只出现在「全部门店」视图。除 KPI 与超时清单外，趋势 / 类型 / 来源 / 师傅排行跟随全部筛选条件。
    </div>

    <!-- ============ 趋势 ============ -->
    <ContentWrap>
      <div class="block-title">
        近 30 天工单趋势
        <span class="block-title__hint">截至 {{ endDateText }}，每日新建与完工双线；完工按实际完工日期归日</span>
      </div>
      <div v-loading="loading">
        <el-empty v-if="!loading && hasNoTrend" :image-size="80" description="近 30 天没有工单" />
        <TrendChart
          v-show="!hasNoTrend"
          :labels="trendLabels"
          :series="[
            { name: '新建工单', data: trendCreated, color: $palette['2157ac'] },
            { name: '完工工单', data: trendFinished, color: $palette['67c23a'] }
          ]"
          height="280px"
        />
      </div>
    </ContentWrap>

    <!-- ============ 类型 / 来源 ============ -->
    <div class="two-col">
      <ContentWrap>
        <div class="block-title">
          售后类型分布
          <span class="block-title__hint">按类型分组的单数</span>
        </div>
        <div v-loading="loading">
          <el-empty v-if="!loading && donutData.length === 0" :image-size="60" description="暂无数据" />
          <DonutChart v-show="donutData.length > 0" :data="donutData" height="260px" />
        </div>
      </ContentWrap>

      <ContentWrap>
        <div class="block-title">
          工单来源分布
          <span class="block-title__hint">1 客户报修 / 2 内部创建 / 3 项目转售后</span>
        </div>
        <div v-loading="loading">
          <el-empty v-if="!loading && sourceRows.length === 0" :image-size="60" description="暂无数据" />
          <TrendChart
            v-show="sourceRows.length > 0"
            :labels="sourceRows.map((row) => row.label)"
            :series="[
              {
                name: '工单数',
                data: sourceRows.map((row) => Number(row.cnt ?? 0)),
                color: $palette['e6a23c'],
                type: 'bar'
              }
            ]"
            height="260px"
          />
        </div>
      </ContentWrap>
    </div>

    <!-- ============ 师傅排行 ============ -->
    <ContentWrap>
      <div class="block-title">
        师傅排行 TOP 10
        <span class="block-title__hint">按处理工单数；平均处理时长 = 接单 → 完工，只算已完工的单</span>
      </div>
      <el-table :data="data.workerRank" size="small" max-height="320" :show-overflow-tooltip="true">
        <el-table-column prop="userName" label="处理人" min-width="140" />
        <el-table-column prop="cnt" label="处理工单" width="100" align="right" />
        <el-table-column prop="finishedCnt" label="已完工" width="90" align="right" />
        <el-table-column label="平均处理时长" min-width="130" align="right">
          <template #default="{ row }">{{ avgHoursText(row.avgHours) }}</template>
        </el-table-column>
        <el-table-column label="完工率" min-width="160">
          <template #default="{ row }">
            <div class="bar-cell">
              <div class="bar-cell__bar">
                <div class="bar-cell__fill" :style="{ width: finishRate(row) }"></div>
              </div>
              <span class="bar-cell__text">{{ finishRate(row) }}</span>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty v-if="!loading && data.workerRank.length === 0" :image-size="60" description="区间内没有派单记录" />
    </ContentWrap>

    <!-- ============ 超时清单 ============ -->
    <ContentWrap>
      <div class="block-title">
        超时未处理清单
        <span class="block-title__hint">
          建单超过 {{ data.kpi.slaHours }} 小时仍未完成；按建单时间升序，最多 50 条；
          不受日期区间与状态筛选影响
        </span>
      </div>
      <el-table :data="data.overdue" size="small" max-height="360" :show-overflow-tooltip="true">
        <el-table-column label="工单号" min-width="160">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="openDetail(row.id)">
              {{ row.ticketNo }}
            </el-link>
          </template>
        </el-table-column>
        <el-table-column prop="customerName" label="客户" min-width="130" />
        <el-table-column prop="typeName" label="类型" min-width="110" />
        <el-table-column label="处理人" min-width="110">
          <template #default="{ row }">{{ row.assignUserName || '未派单' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="AFTERSALE_STATUS[row.status]?.type || 'info'" effect="plain" size="small">
              {{ AFTERSALE_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="建单时间" width="160" align="center">
          <template #default="{ row }">
            <span class="cell-sub">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="已超时" width="110" align="right">
          <template #default="{ row }">
            <span class="is-strong">{{ row.overdueHours ?? 0 }} 小时</span>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty
        v-if="!loading && data.overdue.length === 0"
        :image-size="60"
        description="没有超时工单，状态良好"
      />
    </ContentWrap>

    <!-- 详情抽屉 + 编辑弹窗直接复用售后模块的组件：统计页点进工单后，
         派单 / 完工这些动作要和工单列表里一模一样，抄一份必然会走偏 -->
    <AftersaleDetail ref="detailRef" @refresh="loadData" @edit="openAftersaleForm" />
    <AftersaleForm ref="aftersaleFormRef" @success="loadData" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { statsShortcuts, useStatsRange } from '../useStatsRange'
import { useDeptOptions } from '../../useDeptOptions'
import { useTitle } from '@/hooks/web/useTitle'
import { formatDate } from '@/utils/formatTime'
import { AFTERSALE_STATUS, getTypeList } from '@/api/saas/aftersale'
import {
  getAftersaleStats,
  type StatsAftersaleVO,
  type StatsAftersaleWorker
} from '@/api/saas/stats'
import TrendChart from '../components/TrendChart.vue'
import DonutChart from './DonutChart.vue'
import AftersaleDetail from '../../aftersale/AftersaleDetail.vue'
import AftersaleForm from '../../aftersale/AftersaleForm.vue'

defineOptions({ name: 'SaasStatsAftersale' })

useTitle('售后统计')

const { deptOptions, loadDeptOptions } = useDeptOptions()

const loading = ref(true)
const deptId = ref<number>()
const typeId = ref<number>()
const status = ref<number>()
const typeOptions = ref<{ id: number; name: string }[]>([])
const detailRef = ref()
const aftersaleFormRef = ref()
const { dateRange, rangeParams } = useStatsRange()

const emptyData = (): StatsAftersaleVO => ({
  kpi: { total: 0, pending: 0, processing: 0, finished: 0, overdue: 0, slaHours: 72 },
  trend: { days: 30, points: [] },
  byType: [],
  bySource: [],
  workerRank: [],
  overdue: []
})

const data = ref<StatsAftersaleVO>(emptyData())
const failedBlocks = ref<string[]>([])

const endDateText = computed(() => dateRange.value?.[1] || '今天')

const trendPoints = computed(() => data.value.trend?.points ?? [])
/** 横轴只显示「月-日」，30 个点也看得下；完整日期在 tooltip 里 */
const trendLabels = computed(() => trendPoints.value.map((p) => (p.date || '').slice(5)))
const trendCreated = computed(() => trendPoints.value.map((p) => Number(p.created ?? 0)))
const trendFinished = computed(() => trendPoints.value.map((p) => Number(p.finished ?? 0)))
const hasNoTrend = computed(
  () => trendPoints.value.length === 0 || trendPoints.value.every((p) => !p.created && !p.finished)
)

const donutData = computed(() =>
  (data.value.byType || [])
    .filter((row) => Number(row.cnt ?? 0) > 0)
    .map((row) => ({ name: row.label || '未选类型', value: Number(row.cnt ?? 0) }))
)

const sourceRows = computed(() => data.value.bySource || [])

const avgHoursText = (value?: number | null) => {
  if (value === null || value === undefined) {
    return '—'
  }
  const hours = Number(value)
  if (hours >= 24) {
    return `${(hours / 24).toFixed(1)} 天`
  }
  return `${hours.toFixed(1)} 小时`
}

const finishRate = (row: StatsAftersaleWorker) => {
  const total = Number(row.cnt ?? 0)
  if (total <= 0) return '0%'
  return `${((Number(row.finishedCnt ?? 0) * 100) / total).toFixed(0)}%`
}

const openDetail = (id: number) => {
  detailRef.value?.open(id)
}

/** 详情抽屉里点「编辑」时打开工单表单（复用售后模块的组件，不另写一份） */
const openAftersaleForm = (id: number) => {
  aftersaleFormRef.value?.open(id)
}

/** 请求序号：快速切筛选时，晚到的旧响应不许覆盖新界面 */
let seq = 0

const loadData = async () => {
  const mine = ++seq
  loading.value = true
  try {
    const res = await getAftersaleStats({
      ...rangeParams(),
      deptId: deptId.value,
      typeId: typeId.value,
      status: status.value
    })
    if (mine !== seq) return
    data.value = res
    failedBlocks.value = res.failed || []
  } finally {
    if (mine === seq) loading.value = false
  }
}

onMounted(async () => {
  await loadDeptOptions()
  try {
    typeOptions.value = (await getTypeList()) || []
  } catch {
    // 类型下拉拿不到不该让整页白屏：下拉为空，后端按「全部类型」返回
    typeOptions.value = []
  }
  await loadData()
})
</script>

<style lang="scss" scoped>
@use '../stats-common.scss' as *;

/* 五张 KPI 卡：窄屏两列、宽屏五列 */
.sum-row--five {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

@media (width >= 1200px) {
  .sum-row--five {
    grid-template-columns: repeat(5, minmax(0, 1fr));
  }
}

.is-strong {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-warning, var(--color-palette-e6a23c));
}

.cell-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
}

/* 口径说明里的加粗不要抢视线，只用来标出「哪个数字按什么口径算」 */
.stats-note b {
  font-weight: 600;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
}
</style>
