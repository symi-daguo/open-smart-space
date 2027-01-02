<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="stats-page">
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
            class="!w-180px"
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
        <el-form-item>
          <el-button :loading="loading" @click="loadData">
            <Icon icon="ep:refresh" class="mr-5px" /> 刷新
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <div v-loading="loading" class="sum-row">
      <div class="sum">
        <div class="sum__label">区间收入</div>
        <div class="sum__value">¥{{ money(data.revenue) }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">区间支出</div>
        <div class="sum__value">¥{{ money(data.cost) }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">区间收支结余</div>
        <div class="sum__value" :class="{ 'is-down': isLoss }">¥{{ money(data.grossProfit) }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">结余率</div>
        <div class="sum__value" :class="{ 'is-down': isLoss }"
          >{{ Number(data.grossRate ?? 0).toFixed(1) }}%</div
        >
      </div>
    </div>

    <ContentWrap>
      <div class="block-title">
        近 6 个月收支趋势
        <span class="block-title__hint">固定自然月，与上方日期区间无关</span>
      </div>
      <div v-loading="loading">
        <el-empty
          v-if="!loading && hasNoTrend"
          :image-size="80"
          description="近 6 个月没有收支数据"
        />
        <TrendChart
          v-show="!hasNoTrend"
          :labels="trendRows.map((row) => periodLabel(row.period))"
          :series="trendSeries"
          height="300px"
        />
      </div>
    </ContentWrap>

    <ContentWrap>
      <div class="block-title">
        收支分类 TOP 10
        <span class="block-title__hint">收入按收入类别、支出按支出类别分组</span>
      </div>
      <el-table :data="data.byCategory" size="small" :show-overflow-tooltip="true">
        <el-table-column label="分类" min-width="140">
          <template #default="{ row }">
            <el-tag
              :type="bizTypeOf(row.code) === '1' ? 'success' : 'danger'"
              size="small"
              effect="plain"
            >
              {{ bizTypeOf(row.code) === '1' ? '收入' : '支出' }}
            </el-tag>
            <span class="ml-8px">{{ row.label }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="cnt" label="笔数" width="90" align="right" />
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">¥{{ money(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="占比" min-width="180">
          <template #default="{ row }">
            <div class="bar-cell">
              <div class="bar-cell__bar">
                <div class="bar-cell__fill" :style="{ width: categoryShare(row.amount) }"></div>
              </div>
              <span class="bar-cell__text">{{ categoryShare(row.amount) }}</span>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty
        v-if="!loading && data.byCategory.length === 0"
        :image-size="60"
        description="区间内没有收支凭证"
      />
      <div class="stats-note">
        只统计「已记账」的凭证，已冲正的不计入；按收付款时间归月，不是录单时间。
        单笔凭证金额必须大于 0，收支方向由凭证类型表达，所以这里不会有负数金额。
        「收支结余」是财务口径（实收 − 支出，含期间费用），与方案页的「方案毛利」（实收 −
        产品成本）不是一个数。
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, onMounted, ref } from 'vue'
import { statsShortcuts, useStatsRange } from '../useStatsRange'
import { useTitle } from '@/hooks/web/useTitle'
import { getFinanceStats, type StatsFinanceVO } from '@/api/saas/stats'
import { formatAmount } from '@/utils/format'
import { useDeptOptions } from '../../useDeptOptions'
import TrendChart from '../components/TrendChart.vue'

defineOptions({ name: 'SaasStatsFinance' })

useTitle('财务统计')

const { deptOptions, loadDeptOptions } = useDeptOptions()

const loading = ref(true)
const deptId = ref<number>()
const { dateRange, rangeParams } = useStatsRange()

const data = ref<StatsFinanceVO>({
  revenue: 0,
  cost: 0,
  grossProfit: 0,
  grossRate: 0,
  trend: [],
  byCategory: []
})

const money = (value?: number) =>
  formatAmount(value)

const isLoss = computed(() => Number(data.value.grossProfit ?? 0) < 0)

const trendRows = computed(() => data.value.trend ?? [])

const hasNoTrend = computed(() =>
  trendRows.value.every((row) => Number(row.revenue ?? 0) === 0 && Number(row.cost ?? 0) === 0)
)

const trendSeries = computed(() => [
  { name: '收入', data: trendRows.value.map((row) => Number(row.revenue ?? 0)), color: PALETTE['2157ac'] },
  { name: '支出', data: trendRows.value.map((row) => Number(row.cost ?? 0)), color: PALETTE['f56c6c'] },
  {
    name: '收支结余',
    data: trendRows.value.map((row) => Number(row.grossProfit ?? 0)),
    color: PALETTE['67c23a'],
    type: 'bar' as const
  }
])

/** 分类 code 形如 "1|回款"，前缀就是收支类型 */
const bizTypeOf = (code?: string | null) => (code && code.includes('|') ? code.split('|')[0] : '2')

const categoryShare = (amount?: number) => {
  const total = data.value.byCategory.reduce((sum, row) => sum + Number(row.amount ?? 0), 0)
  if (total <= 0) return '0%'
  return `${(((amount ?? 0) * 100) / total).toFixed(1)}%`
}

const periodLabel = (period?: string) => {
  if (!period || period.length < 7) return period || ''
  return `${Number(period.slice(5, 7))}月`
}

/** 请求序号：快速切筛选时，晚到的旧响应不许覆盖新界面 */
let seq = 0

const loadData = async () => {
  const mine = ++seq
  loading.value = true
  try {
    const res = await getFinanceStats({
      ...rangeParams(),
      deptId: deptId.value
    })
    if (mine !== seq) return
    data.value = res
  } finally {
    if (mine === seq) loading.value = false
  }
}

onMounted(async () => {
  await loadDeptOptions()
  await loadData()
})
</script>

<style lang="scss" scoped>
@use '../stats-common.scss' as *;

.ml-8px {
  margin-left: 8px;
}
</style>
