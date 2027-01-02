<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div>
    <el-form label-width="110px" class="max-w-560px">
      <el-form-item label="单据类型">
        <el-radio-group
          :model-value="orderType"
          @update:model-value="(v: any) => $emit('update:orderType', v)"
        >
          <el-radio value="SALE_ORDER" :disabled="!!preview?.saleOrderNo">销售单</el-radio>
          <el-radio value="PROJECT_OUT" :disabled="!!preview?.projectOutNo">项目出货单</el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="出库仓库" required>
        <el-select
          :model-value="warehouseId"
          placeholder="请选择出库仓库"
          class="!w-320px"
          @update:model-value="(v: string) => $emit('update:warehouseId', v)"
        >
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
      </el-form-item>

      <el-form-item v-if="orderType === 'PROJECT_OUT'" label="项目" required>
        <el-select
          :model-value="projectId"
          placeholder="选择要出货的项目"
          class="!w-320px"
          @update:model-value="(v: string) => $emit('update:projectId', v)"
        >
          <el-option v-for="p in projectOptions" :key="p.id" :label="`${p.projectNo || ''} ${p.name}`" :value="p.id" />
        </el-select>
        <div v-if="!projectOptions.length" class="cell-sub mt-4px">
          该方案还没有关联项目，请先到「项目管理」建一个再回来出货
        </div>
      </el-form-item>

      <el-form-item v-if="orderType === 'PROJECT_OUT'" label="领用人">
        <el-input
          :model-value="receiverName"
          placeholder="施工现场领用人（可空）"
          class="!w-320px"
          @update:model-value="(v: string) => $emit('update:receiverName', v)"
        />
      </el-form-item>
    </el-form>

    <el-descriptions :column="2" border class="mt-8px max-w-720px">
      <el-descriptions-item label="方案">{{ preview?.planNo }} {{ preview?.planName }}</el-descriptions-item>
      <el-descriptions-item label="客户">{{ preview?.customerName || '—' }}</el-descriptions-item>
      <el-descriptions-item label="下单点位">{{ selectedCount }} 个 / {{ selectedQty }} 件</el-descriptions-item>
      <el-descriptions-item label="点位金额">¥{{ fmt(selectedAmount) }}</el-descriptions-item>
    </el-descriptions>

    <el-alert
      v-if="shortageCount"
      class="mt-12px max-w-720px"
      type="warning"
      :closable="false"
      show-icon
      :title="`其中 ${shortageCount} 个产品库存不足，下单后仍需等货`"
    />
  </div>
</template>

<script setup lang="ts">
import type { ConvertPreview, ProjectOption } from '@/api/saas/plan/convert'

defineOptions({ name: 'PlanConvertStepOrder' })

defineProps<{
  preview?: ConvertPreview
  orderType: string
  warehouseId: string
  warehouses: any[]
  projectId: string
  projectOptions: ProjectOption[]
  receiverName: string
  selectedCount: number
  selectedQty: number
  selectedAmount: number
  shortageCount: number
}>()

defineEmits([
  'update:orderType',
  'update:warehouseId',
  'update:projectId',
  'update:receiverName'
])

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))
</script>

<style lang="scss" scoped>
.mt-4px {
  margin-top: 4px;
}
.mt-8px {
  margin-top: 8px;
}
.mt-12px {
  margin-top: 12px;
}
.max-w-560px {
  max-width: 560px;
}
.max-w-720px {
  max-width: 720px;
}
.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
