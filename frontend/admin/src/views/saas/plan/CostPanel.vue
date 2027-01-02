<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-loading="loading" class="cost-panel">
    <!-- 成本价没维护的提示放最上面：数字看着漂亮，可能只是没填成本 -->
    <el-alert v-if="warnings.length" type="warning" :closable="false" show-icon class="mb-12px">
      <template #title>成本数据不完整，毛利可能虚高</template>
      <div v-for="w in warnings" :key="w" class="warn-line">{{ w }}</div>
    </el-alert>

    <div class="stat-row">
      <div class="stat">
        <div class="stat-label">实收</div>
        <div class="stat-value">¥{{ fmt(data.finalAmount) }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">成本</div>
        <div class="stat-value cost">¥{{ fmt(data.costAmount) }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">毛利</div>
        <div class="stat-value" :class="{ 'is-loss': isLoss }">¥{{ fmt(data.grossProfit) }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">毛利率</div>
        <div class="stat-value" :class="rateClass(data.grossRate)">{{ rateText(data.grossRate) }}</div>
      </div>
    </div>

    <el-table
      v-if="rows.length"
      :data="rows"
      class="saas-table"
      size="small"
      :row-class-name="rowClassName"
    >
      <el-table-column label="产品" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="cell-main">{{ row.productName || '—' }}</span>
          <el-tag v-if="row.isGift" type="info" size="small" effect="plain" class="ml-6px">赠品</el-tag>
          <div v-if="row.productModel" class="cell-sub">{{ row.productModel }}</div>
        </template>
      </el-table-column>
      <el-table-column label="数量" prop="quantity" width="64" align="center" class-name="tabular-nums" />
      <el-table-column label="成本价" width="100" align="right" class-name="tabular-nums">
        <template #default="{ row }">
          <span v-if="row.costPrice == null" class="text-muted">—</span>
          <span v-else class="price-cost">¥{{ fmt(row.costPrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="成本小计" width="110" align="right" class-name="tabular-nums">
        <template #default="{ row }">¥{{ fmt(row.costAmount) }}</template>
      </el-table-column>
      <el-table-column label="折后金额" width="110" align="right" class-name="tabular-nums">
        <template #default="{ row }">¥{{ fmt(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="毛利" width="110" align="right" class-name="tabular-nums">
        <template #default="{ row }">
          <span :class="Number(row.grossProfit) < 0 ? 'text-danger' : ''">¥{{ fmt(row.grossProfit) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="毛利率" width="90" align="right" class-name="tabular-nums">
        <template #default="{ row }">
          <span :class="rateClass(row.grossRate)">{{ rateText(row.grossRate) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="提示" width="120">
        <template #default="{ row }">
          <el-tag v-if="row.priceIsStale" type="warning" size="small" effect="light">未维护成本价</el-tag>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>

    <el-empty v-else-if="!loading" description="这个方案还没有明细" :image-size="80" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getPlanCost, type PlanCostItem, type PlanCostVO } from '@/api/saas/plan'

defineOptions({ name: 'SaasPlanCostPanel' })

const props = defineProps<{ planId: string }>()

const loading = ref(false)
const data = ref<Partial<PlanCostVO>>({})

const rows = computed<PlanCostItem[]>(() => data.value.items || [])
const warnings = computed<string[]>(() => data.value.warnings || [])
const isLoss = computed(() => Number(data.value.grossProfit || 0) < 0)

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

/** 后端已经算好毛利率；为 null 表示实收/折后金额为 0，不是 0% */
const rateText = (rate?: number | null) => (rate == null ? '—' : Number(rate).toFixed(1) + '%')

/** 和产品库的毛利列保持同一套配色：<15% 红、15-30% 橙、>30% 绿 */
const rateClass = (rate?: number | null) => {
  if (rate == null) return 'text-muted'
  const r = Number(rate)
  if (r < 15) return 'text-danger'
  if (r < 30) return 'text-warning'
  return 'text-success'
}

/** 成本价缺失的行整行标黄 */
const rowClassName = ({ row }: { row: PlanCostItem }) => (row.priceIsStale ? 'row-stale' : '')

const load = async (id: string) => {
  loading.value = true
  try {
    data.value = await getPlanCost(id)
  } finally {
    loading.value = false
  }
}

watch(
  () => props.planId,
  (id) => {
    if (id) load(id)
  },
  { immediate: true }
)
</script>

<style lang="scss" scoped>
.cost-panel {
  min-height: 80px;
}

.warn-line {
  font-size: 12px;
  line-height: 20px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 16px;
}

.stat {
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px solid var(--color-palette-ededf3);
}

.stat-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat-value {
  margin-top: 8px;
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
  font-variant-numeric: tabular-nums;

  &.cost {
    color: var(--warning-text);
  }

  &.is-loss {
    color: var(--el-color-danger);
  }
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.price-cost {
  color: var(--warning-text);
  font-weight: 500;
}

/* el-table 的行渲染在子组件里，scoped 必须穿透 */
:deep(.row-stale) {
  background: var(--state-warning-bg);
}

:deep(.row-stale:hover > td) {
  background: var(--state-warning-border) !important;
}

.text-muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-size: 12px;
}
</style>
