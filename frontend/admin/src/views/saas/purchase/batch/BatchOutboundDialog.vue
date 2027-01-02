<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog v-model="visible" title="按批次出库（FEFO 建议）" width="820px" append-to-body>
    <el-form :inline="true" label-width="72px">
      <el-form-item label="仓库">
        <el-select v-model="form.warehouseId" placeholder="选择仓库" class="!w-180px">
          <el-option v-for="w in warehouseOptions" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="产品">
        <el-select v-model="form.productId" placeholder="选择产品" filterable class="!w-220px">
          <el-option v-for="p in productOptions" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="数量">
        <el-input-number v-model="form.quantity" :min="1" :controls="false" class="!w-100px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" plain @click="loadSuggest">生成建议</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      v-if="suggest.rows"
      :type="suggest.enough ? 'success' : 'warning'"
      :closable="false"
      show-icon
      class="mb-10px"
      :title="`可用 ${suggest.totalAvailable || 0}，本次需要 ${suggest.requestQty || 0}` +
        (suggest.enough ? '，够出' : '，不够出，请调整数量')"
    />

    <el-table :data="rows" size="small" border empty-text="点「生成建议」按有效期排出扣减清单">
      <el-table-column label="批次号" width="150" prop="batchNo" />
      <el-table-column label="有效期" width="120" align="center">
        <template #default="{ row }">{{ row.expireDate || '不限期' }}</template>
      </el-table-column>
      <el-table-column label="可用" width="90" align="right" prop="availableQty" />
      <el-table-column label="本次扣减（可改）" width="160">
        <template #default="{ row }">
          <el-input-number
            v-model="row.suggestQty"
            :min="0"
            :max="row.availableQty"
            :controls="false"
            size="small"
          />
        </template>
      </el-table-column>
      <el-table-column label="备注" min-width="150">
        <template #default="{ row }">
          <el-tag v-if="row.expired" type="danger" effect="light" size="small">已过期</el-tag>
          <span v-else-if="row.daysToExpire != null" class="cell-sub">{{ row.daysToExpire }} 天后到期</span>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认出库</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { getFefoSuggest, outboundByBatch } from '@/api/saas/purchase'

defineOptions({ name: 'SaasPurchaseBatchOutbound' })

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const saving = ref(false)
const warehouseOptions = ref<any[]>([])
const productOptions = ref<any[]>([])
const form = ref<any>({ warehouseId: undefined, productId: undefined, quantity: 1 })
const suggest = ref<any>({})
const rows = ref<any[]>([])

const open = (warehouses: any[], products: any[]) => {
  warehouseOptions.value = warehouses
  productOptions.value = products
  form.value = { warehouseId: undefined, productId: undefined, quantity: 1 }
  suggest.value = {}
  rows.value = []
  visible.value = true
}
defineExpose({ open })

const loadSuggest = async () => {
  if (!form.value.warehouseId || !form.value.productId) {
    message.warning('请先选仓库与产品')
    return
  }
  const data = await getFefoSuggest(form.value.warehouseId, form.value.productId, form.value.quantity)
  suggest.value = data || {}
  rows.value = (data?.rows || []).map((row: any) => ({ ...row }))
}

const submit = async () => {
  const items = rows.value
    .filter((row: any) => Number(row.suggestQty) > 0)
    .map((row: any) => ({ batchNo: row.batchNo, quantity: Number(row.suggestQty) }))
  if (items.length === 0) {
    message.warning('请先填扣减数量')
    return
  }
  saving.value = true
  try {
    await outboundByBatch({
      warehouseId: form.value.warehouseId,
      productId: form.value.productId,
      remark: '按批次出库（FEFO）',
      items
    })
    message.success('出库完成')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
