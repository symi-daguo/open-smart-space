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
        <div class="sum__label">区间新开项目</div>
        <div class="sum__value">{{ data.total }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">本月签约金额</div>
        <div class="sum__value">¥{{ money(data.monthAmount) }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">上月签约金额</div>
        <div class="sum__value">¥{{ money(data.lastMonthAmount) }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">签约金额环比</div>
        <div class="sum__value" :class="growthTone">{{ growthText }}</div>
      </div>
    </div>

    <div class="two-col">
      <ContentWrap>
        <div class="block-title">
          按状态
          <span class="block-title__hint">区间内新开的项目</span>
        </div>
        <el-table :data="data.byStatus" size="small" :show-overflow-tooltip="true">
          <el-table-column prop="label" label="状态" min-width="110" />
          <el-table-column prop="cnt" label="项目数" width="90" align="right" />
          <el-table-column label="占比" min-width="140">
            <template #default="{ row }">
              <div class="bar-cell">
                <div class="bar-cell__bar">
                  <div class="bar-cell__fill" :style="{ width: countShare(row.cnt) }"></div>
                </div>
                <span class="bar-cell__text">{{ countShare(row.cnt) }}</span>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <el-empty
          v-if="!loading && data.byStatus.length === 0"
          :image-size="60"
          description="区间内没有新开项目"
        />
      </ContentWrap>

      <ContentWrap>
        <div class="block-title">
          按门店
          <span class="block-title__hint">项目数与签约金额</span>
        </div>
        <el-table :data="data.byDept" size="small" max-height="320" :show-overflow-tooltip="true">
          <el-table-column prop="label" label="门店" min-width="120" />
          <el-table-column prop="cnt" label="项目数" width="80" align="right" />
          <el-table-column label="签约金额" min-width="130" align="right">
            <template #default="{ row }">¥{{ money(row.amount) }}</template>
          </el-table-column>
          <el-table-column label="占比" min-width="120">
            <template #default="{ row }">
              <div class="bar-cell">
                <div class="bar-cell__bar">
                  <div class="bar-cell__fill" :style="{ width: amountShare(row.amount) }"></div>
                </div>
                <span class="bar-cell__text">{{ amountShare(row.amount) }}</span>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <el-empty
          v-if="!loading && data.byDept.length === 0"
          :image-size="60"
          description="暂无数据"
        />
      </ContentWrap>
    </div>

    <div class="stats-note">
      签约金额口径：项目表本身不存金额（方案改价时项目金额要跟着变，冗余一份就会对不上），
      所以取项目关联方案的折后总额。只有方案状态为「已签约 / 施工中 / 已完工」的才计入 ——
      草稿和待签单的金额是报价不是成交额；这类项目仍然计入项目数，只是金额记 0。
      已作废的项目不计入金额环比。
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { statsShortcuts, useStatsRange } from '../useStatsRange'
import { useTitle } from '@/hooks/web/useTitle'
import { getProjectStats, type StatsProjectVO } from '@/api/saas/stats'
import { formatAmount } from '@/utils/format'
import { useDeptOptions } from '../../useDeptOptions'

defineOptions({ name: 'SaasStatsProject' })

useTitle('项目统计')

const { deptOptions, loadDeptOptions } = useDeptOptions()

const loading = ref(true)
const deptId = ref<number>()
const { dateRange, rangeParams } = useStatsRange()

const data = ref<StatsProjectVO>({
  total: 0,
  byStatus: [],
  byDept: [],
  monthAmount: 0,
  lastMonthAmount: 0,
  monthGrowthRate: null
})

const money = (value?: number) =>
  formatAmount(value)

const countShare = (cnt?: number) => {
  const total = Number(data.value.total ?? 0)
  if (total <= 0) return '0%'
  return `${(((cnt ?? 0) * 100) / total).toFixed(1)}%`
}

const amountShare = (amount?: number) => {
  const total = data.value.byDept.reduce((sum, row) => sum + Number(row.amount ?? 0), 0)
  if (total <= 0) return '0%'
  return `${(((amount ?? 0) * 100) / total).toFixed(1)}%`
}

const growthText = computed(() => {
  const value = data.value.monthGrowthRate
  if (value === null || value === undefined) return '—'
  return `${Number(value) > 0 ? '+' : ''}${Number(value).toFixed(1)}%`
})

const growthTone = computed(() => {
  const value = data.value.monthGrowthRate
  if (value === null || value === undefined) return ''
  return Number(value) >= 0 ? 'is-up' : 'is-down'
})

/** 请求序号：快速切筛选时，晚到的旧响应不许覆盖新界面 */
let seq = 0

const loadData = async () => {
  const mine = ++seq
  loading.value = true
  try {
    const res = await getProjectStats({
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
</style>
