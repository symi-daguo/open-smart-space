<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="stats-page">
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

    <!-- ============ 汇总 ============ -->
    <div v-loading="loading" class="sum-row">
      <div class="sum">
        <div class="sum__label">区间新增客户</div>
        <div class="sum__value">{{ data.total }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">本月新增</div>
        <div class="sum__value">{{ data.monthNew }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">上月新增</div>
        <div class="sum__value">{{ data.lastMonthNew }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">新增环比</div>
        <div class="sum__value" :class="growthTone">{{ growthText }}</div>
      </div>
    </div>

    <!-- ============ 状态 + 业务员 ============ -->
    <div class="two-col">
      <ContentWrap>
        <div class="block-title">
          按状态
          <span class="block-title__hint">区间内新增的客户</span>
        </div>
        <el-table :data="data.byStatus" size="small" :show-overflow-tooltip="true">
          <el-table-column prop="label" label="状态" min-width="110" />
          <el-table-column prop="cnt" label="数量" width="90" align="right" />
          <el-table-column label="占比" min-width="140">
            <template #default="{ row }">
              <div class="bar-cell">
                <div class="bar-cell__bar">
                  <div class="bar-cell__fill" :style="{ width: share(row.cnt) }"></div>
                </div>
                <span class="bar-cell__text">{{ share(row.cnt) }}</span>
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
          description="区间内没有新增客户"
        />
      </ContentWrap>

      <ContentWrap>
        <div class="block-title">
          按业务员
          <span class="block-title__hint">谁拉来的客最多</span>
        </div>
        <el-table :data="data.byOwner" size="small" max-height="320" :show-overflow-tooltip="true">
          <el-table-column prop="label" label="业务员" min-width="120" />
          <el-table-column prop="cnt" label="数量" width="90" align="right" />
          <el-table-column label="占比" min-width="140">
            <template #default="{ row }">
              <div class="bar-cell">
                <div class="bar-cell__bar">
                  <div class="bar-cell__fill" :style="{ width: share(row.cnt) }"></div>
                </div>
                <span class="bar-cell__text">{{ share(row.cnt) }}</span>
              </div>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <el-empty
          v-if="!loading && data.byOwner.length === 0"
          :image-size="60"
          description="暂无数据"
        />
      </ContentWrap>
    </div>

    <!-- ============ 渠道 ============ -->
    <ContentWrap>
      <div class="block-title">
        按来源渠道
        <span class="block-title__hint">「未填渠道」本身就是一个该被看见的数</span>
      </div>
      <el-table :data="data.byChannel" size="small" :show-overflow-tooltip="true">
        <el-table-column prop="label" label="渠道" min-width="160" />
        <el-table-column prop="cnt" label="数量" width="100" align="right" />
        <el-table-column label="占比" min-width="200">
          <template #default="{ row }">
            <div class="bar-cell">
              <div class="bar-cell__bar">
                <div class="bar-cell__fill" :style="{ width: share(row.cnt) }"></div>
              </div>
              <span class="bar-cell__text">{{ share(row.cnt) }}</span>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty
        v-if="!loading && data.byChannel.length === 0"
        :image-size="60"
        description="暂无数据"
      />
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { statsShortcuts, useStatsRange } from '../useStatsRange'
import { useTitle } from '@/hooks/web/useTitle'
import { getCustomerStats, type StatsCustomerVO } from '@/api/saas/stats'
import { useDeptOptions } from '../../useDeptOptions'

defineOptions({ name: 'SaasStatsCustomer' })

useTitle('客户统计')

const { deptOptions, loadDeptOptions } = useDeptOptions()

const loading = ref(true)
const deptId = ref<number>()
const { dateRange, rangeParams } = useStatsRange()

const data = ref<StatsCustomerVO>({
  total: 0,
  byStatus: [],
  byChannel: [],
  byOwner: [],
  monthNew: 0,
  lastMonthNew: 0,
  newGrowthRate: null
})

const share = (cnt?: number) => {
  const total = Number(data.value.total ?? 0)
  if (total <= 0) return '0%'
  return `${(((cnt ?? 0) * 100) / total).toFixed(1)}%`
}

const growthText = computed(() => {
  const value = data.value.newGrowthRate
  if (value === null || value === undefined) {
    return '—'
  }
  return `${Number(value) > 0 ? '+' : ''}${Number(value).toFixed(1)}%`
})

const growthTone = computed(() => {
  const value = data.value.newGrowthRate
  if (value === null || value === undefined) return ''
  return Number(value) >= 0 ? 'is-up' : 'is-down'
})

/** 请求序号：快速切筛选时，晚到的旧响应不许覆盖新界面 */
let seq = 0

const loadData = async () => {
  const mine = ++seq
  loading.value = true
  try {
    const res = await getCustomerStats({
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
