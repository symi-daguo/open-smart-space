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
        <div class="sum__label">在库 SKU</div>
        <div class="sum__value">{{ data.skuCount }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">库存总数量</div>
        <div class="sum__value">{{ data.totalQuantity }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">库存总值</div>
        <div class="sum__value">¥{{ money(data.totalValue) }}</div>
      </div>
      <div class="sum">
        <div class="sum__label">库存周转次数</div>
        <div class="sum__value">{{ Number(data.turnoverRate ?? 0).toFixed(2) }}</div>
      </div>
    </div>

    <ContentWrap>
      <div class="block-title">
        按仓库
        <span class="block-title__hint">当前时点快照，不随日期区间变化</span>
      </div>
      <el-table :data="data.byWarehouse" size="small" :show-overflow-tooltip="true">
        <el-table-column prop="warehouseName" label="仓库" min-width="140" />
        <el-table-column prop="skuCount" label="SKU 数" width="100" align="right" />
        <el-table-column prop="quantity" label="总数量" width="110" align="right" />
        <el-table-column label="总价值" width="150" align="right">
          <template #default="{ row }">¥{{ money(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="占比" min-width="180">
          <template #default="{ row }">
            <div class="bar-cell">
              <div class="bar-cell__bar">
                <div class="bar-cell__fill" :style="{ width: valueShare(row.amount) }"></div>
              </div>
              <span class="bar-cell__text">{{ valueShare(row.amount) }}</span>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty
        v-if="!loading && data.byWarehouse.length === 0"
        :image-size="60"
        description="还没有在库的货"
      />
      <div class="stats-note">{{ data.turnoverNote }}</div>
    </ContentWrap>

    <ContentWrap>
      <div class="block-title">
        滞销预警（{{ data.slowMovingDays }} 天无出库）
        <span class="block-title__hint"
          >按占用资金倒序；「从未出库」比「很久没出库」更值得处理</span
        >
      </div>
      <el-table :data="data.slowMoving" size="small" max-height="420" :show-overflow-tooltip="true">
        <el-table-column label="产品" min-width="200">
          <template #default="{ row }">{{ productName(row) }}</template>
        </el-table-column>
        <el-table-column prop="quantity" label="在库数量" width="100" align="right" />
        <el-table-column label="占用资金" width="140" align="right">
          <template #default="{ row }">¥{{ money(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="最近出库" width="170">
          <template #default="{ row }">
            {{ row.lastOutTime ? formatDate(row.lastOutTime, 'YYYY-MM-DD HH:mm') : '从未出库' }}
          </template>
        </el-table-column>
        <el-table-column label="滞留天数" width="110" align="right">
          <template #default="{ row }">
            <span :class="{ 'is-warn': (row.idleDays ?? 999) >= 90 }">
              {{ row.idleDays === null || row.idleDays === undefined ? '—' : row.idleDays + ' 天' }}
            </span>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty
        v-if="!loading && data.slowMoving.length === 0"
        :image-size="60"
        description="没有滞销产品"
      />
      <div class="stats-note">
        滞销按「区间结束日」向前推 {{ data.slowMovingDays }} 天判定：最近一次出库早于这个时点，
        或者一次都没出过库。翻历史月份的报表时，看到的是那个时点的状态。
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { statsShortcuts, useStatsRange } from '../useStatsRange'
import { useTitle } from '@/hooks/web/useTitle'
import { getProductSimpleList } from '@/api/saas/product'
import { getStockStats, type SlowMoving, type StatsStockVO } from '@/api/saas/stats'
import { useDeptOptions } from '../../useDeptOptions'
import { formatAmount } from '@/utils/format'

defineOptions({ name: 'SaasStatsStock' })

useTitle('库存统计')

const { deptOptions, loadDeptOptions } = useDeptOptions()

const loading = ref(true)
const deptId = ref<number>()
const { dateRange, rangeParams } = useStatsRange()

const data = ref<StatsStockVO>({
  skuCount: 0,
  totalQuantity: 0,
  totalValue: 0,
  byWarehouse: [],
  slowMoving: [],
  slowMovingDays: 60,
  monthOutQuantity: 0,
  avgQuantity: 0,
  turnoverRate: 0,
  turnoverNote: ''
})

/**
 * 产品名兜底映射
 *
 * 后端的滞销查询会 join prd_product 取名，但「公开产品」（scope = 2）属于平台租户，
 * 会被租户拦截器挡在 join 之外，只能返回「产品 #id」。
 * 产品简单列表接口本来就放开了公开产品的可见性，用它补一次名字最省事。
 */
const productNames = ref<Record<number, string>>({})

const money = (value?: number) =>
  formatAmount(value)

const valueShare = (amount?: number) => {
  const total = Number(data.value.totalValue ?? 0)
  if (total <= 0) return '0%'
  return `${(((amount ?? 0) * 100) / total).toFixed(1)}%`
}

const productName = (row: SlowMoving) => productNames.value[row.productId] || row.productName

const loadProducts = async () => {
  try {
    const list = await getProductSimpleList()
    const map: Record<number, string> = {}
    ;(list || []).forEach((item: any) => {
      map[item.id] = item.model ? `${item.name} · ${item.model}` : item.name
    })
    productNames.value = map
  } catch {
    // 拿不到产品名就用后端返回的「产品 #id」，不影响统计本身
  }
}

/** 请求序号：快速切筛选时，晚到的旧响应不许覆盖新界面 */
let seq = 0

const loadData = async () => {
  const mine = ++seq
  loading.value = true
  try {
    const res = await getStockStats({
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
  await loadProducts()
  await loadData()
})
</script>

<style lang="scss" scoped>
@use '../stats-common.scss' as *;

.is-warn {
  color: var(--color-palette-f56c6c);
}
</style>
