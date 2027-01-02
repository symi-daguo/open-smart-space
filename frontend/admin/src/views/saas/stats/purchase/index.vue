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

    <div v-loading="loading" class="sum-row sum-row--two">
      <div class="sum">
        <div class="sum__label">区间采购单数</div>
        <div class="sum__value">{{ data.total }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">区间采购金额</div>
        <div class="sum__value">¥{{ money(data.totalAmount) }}</div>
      </div>
    </div>

    <div class="two-col">
      <ContentWrap>
        <div class="block-title">
          按状态
          <span class="block-title__hint">单数与金额</span>
        </div>
        <el-table :data="data.byStatus" size="small" :show-overflow-tooltip="true">
          <el-table-column prop="label" label="状态" min-width="100" />
          <el-table-column prop="cnt" label="单数" width="80" align="right" />
          <el-table-column label="金额" min-width="130" align="right">
            <template #default="{ row }">¥{{ money(row.amount) }}</template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <el-empty
          v-if="!loading && data.byStatus.length === 0"
          :image-size="60"
          description="区间内没有采购单"
        />
      </ContentWrap>

      <ContentWrap>
        <div class="block-title">
          供应商 TOP 10
          <span class="block-title__hint">按采购金额，不含已取消</span>
        </div>
        <el-table
          :data="data.topSuppliers"
          size="small"
          max-height="320"
          :show-overflow-tooltip="true"
        >
          <el-table-column prop="label" label="供应商" min-width="140" />
          <el-table-column prop="cnt" label="单数" width="80" align="right" />
          <el-table-column label="金额" min-width="130" align="right">
            <template #default="{ row }">¥{{ money(row.amount) }}</template>
          </el-table-column>
          <el-table-column label="占比" min-width="120">
            <template #default="{ row }">
              <div class="bar-cell">
                <div class="bar-cell__bar">
                  <div class="bar-cell__fill" :style="{ width: supplierShare(row.amount) }"></div>
                </div>
                <span class="bar-cell__text">{{ supplierShare(row.amount) }}</span>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <el-empty
          v-if="!loading && data.topSuppliers.length === 0"
          :image-size="60"
          description="暂无数据"
        />
      </ContentWrap>
    </div>

    <ContentWrap>
      <div class="block-title">
        近 6 个月采购金额
        <span class="block-title__hint">固定自然月，与上方日期区间无关；已取消的单不计入</span>
      </div>
      <div v-loading="loading">
        <el-empty
          v-if="!loading && hasNoTrend"
          :image-size="80"
          description="近 6 个月没有采购数据"
        />
        <TrendChart
          v-show="!hasNoTrend"
          :labels="trendRows.map((row) => periodLabel(row.code))"
          :series="[
            {
              name: '采购金额',
              data: trendRows.map((row) => Number(row.amount ?? 0)),
              color: $palette['e6a23c'],
              type: 'bar'
            }
          ]"
          height="260px"
        />
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { statsShortcuts, useStatsRange } from '../useStatsRange'
import { useTitle } from '@/hooks/web/useTitle'
import { getPurchaseStats, type StatsPurchaseVO } from '@/api/saas/stats'
import { formatAmount } from '@/utils/format'
import { useDeptOptions } from '../../useDeptOptions'
import TrendChart from '../components/TrendChart.vue'

defineOptions({ name: 'SaasStatsPurchase' })

useTitle('采购统计')

const { deptOptions, loadDeptOptions } = useDeptOptions()

const loading = ref(true)
const deptId = ref<number>()
const { dateRange, rangeParams } = useStatsRange()

const data = ref<StatsPurchaseVO>({
  total: 0,
  totalAmount: 0,
  byStatus: [],
  topSuppliers: [],
  monthlyTrend: []
})

const money = (value?: number) =>
  formatAmount(value)

const supplierShare = (amount?: number) => {
  const total = data.value.topSuppliers.reduce((sum, row) => sum + Number(row.amount ?? 0), 0)
  if (total <= 0) return '0%'
  return `${(((amount ?? 0) * 100) / total).toFixed(1)}%`
}

const trendRows = computed(() => data.value.monthlyTrend ?? [])

/** 六个月全是 0 时不要画一条贴地的直线，直接给空状态 */
const hasNoTrend = computed(() => trendRows.value.every((row) => Number(row.amount ?? 0) === 0))

const periodLabel = (period?: string | null) => {
  if (!period || period.length < 7) return period || ''
  return `${Number(period.slice(5, 7))}月`
}

/** 请求序号：快速切筛选时，晚到的旧响应不许覆盖新界面 */
let seq = 0

const loadData = async () => {
  const mine = ++seq
  loading.value = true
  try {
    const res = await getPurchaseStats({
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

.sum-row--two {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}
</style>
