<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div>
    <el-form :inline="true" class="-mb-15px">
      <el-form-item label="方案">
        <el-select
          :model-value="planId"
          filterable
          remote
          :remote-method="(kw: string) => $emit('search', kw)"
          :loading="loading"
          placeholder="输入方案名称搜索"
          class="!w-380px"
          @update:model-value="(v: string) => $emit('update:planId', v)"
          @change="$emit('change')"
        >
          <el-option v-for="p in options" :key="p.id" :label="`${p.planNo || ''} ${p.name}`" :value="p.id">
            <span class="tabular-nums">{{ p.planNo }}</span>
            <span class="ml-8px">{{ p.name }}</span>
            <span class="option-sub">{{ p.customerName || '—' }}</span>
          </el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="库存口径">
        <el-select
          :model-value="warehouseId"
          clearable
          placeholder="全部仓库合计"
          class="!w-200px"
          @update:model-value="(v: string) => $emit('update:warehouseId', v)"
          @change="$emit('warehouseChange')"
        >
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
      </el-form-item>
    </el-form>

    <el-empty v-if="!preview" description="先选择一个方案，再往下走" />

    <template v-else>
      <el-descriptions :column="3" border class="mt-16px">
        <el-descriptions-item label="方案编号">{{ preview.planNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="方案名称">{{ preview.planName }}</el-descriptions-item>
        <el-descriptions-item label="客户">{{ preview.customerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="statusType(preview.status)" effect="light" round>{{ preview.statusLabel }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="应付合计">¥{{ fmt(preview.finalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="点位">
          {{ preview.totalItems }} 行 / 共 {{ preview.totalQty }} 件
        </el-descriptions-item>
      </el-descriptions>

      <!-- 已生成的单据分开显示：销售单与出货单是两条独立的线，互不禁用 -->
      <el-alert v-if="convertedText" class="mt-12px" type="info" :closable="false" show-icon :title="convertedText" />
      <el-alert
        v-if="preview.blockReason"
        class="mt-12px"
        type="warning"
        :closable="false"
        show-icon
        :title="preview.blockReason"
      />

      <el-alert
        v-if="shortageRows.length"
        class="mt-12px"
        type="error"
        :closable="false"
        show-icon
        :title="`有 ${shortageRows.length} 个产品库存不足，仍可继续（预览不会锁库存）`"
      >
        <el-table :data="shortageRows" size="small" class="mt-8px">
          <el-table-column label="产品" min-width="200">
            <template #default="{ row }">
              <div>{{ row.productName }}</div>
              <div class="cell-sub">{{ row.productModel || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="需求" prop="demandQty" width="80" align="right" />
          <el-table-column label="现有" prop="stockQty" width="80" align="right" />
          <el-table-column label="缺口" width="80" align="right">
            <template #default="{ row }">
              <span class="text-danger">{{ row.gapQty }}</span>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
      </el-alert>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ConvertPreview, PlanOption } from '@/api/saas/plan/convert'

defineOptions({ name: 'PlanConvertStepPlan' })

const props = defineProps<{
  // 可空：el-select 的 clearable 清空时给的是 undefined，声明成必填 string 会让 vue-tsc 报错
  planId?: string
  warehouseId?: string
  warehouses: any[]
  options: PlanOption[]
  loading: boolean
  preview?: ConvertPreview
  shortageRows: any[]
}>()

defineEmits(['update:planId', 'update:warehouseId', 'change', 'warehouseChange', 'search'])

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))
const statusType = (s?: number) => (s === 1 ? 'info' : s === 2 ? 'warning' : 'success')

const convertedText = computed(() => {
  const parts: string[] = []
  if (props.preview?.saleOrderNo) parts.push(`销售单 ${props.preview.saleOrderNo}`)
  if (props.preview?.projectOutNo) parts.push(`项目出货单 ${props.preview.projectOutNo}`)
  return parts.length ? `该方案已生成：${parts.join('、')}（同一类型不能重复生成）` : ''
})
</script>

<style lang="scss" scoped>
.mt-8px {
  margin-top: 8px;
}
.mt-12px {
  margin-top: 12px;
}
.mt-16px {
  margin-top: 16px;
}
.ml-8px {
  margin-left: 8px;
}
.option-sub {
  float: right;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-size: 12px;
}
.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
.text-danger {
  /* 颜色由全局 .text-danger 提供（brand.css），此处只保留加粗 */
  font-weight: 600;
}
</style>
