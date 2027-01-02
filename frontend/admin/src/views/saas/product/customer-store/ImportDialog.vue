<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="从公司产品库导入"
    width="860px"
    :close-on-click-modal="false"
    append-to-body
  >
    <div class="import-toolbar">
      <el-input
        v-model="keyword"
        placeholder="产品名称 / 型号 / 条码"
        clearable
        class="!w-260px"
        @keyup.enter="loadCandidates"
      />
      <el-button @click="loadCandidates"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
      <span class="hint">
        列表只包含公司产品库（公开产品）中、尚未加入该客户清单的产品；导入后再按需调整专属价
      </span>
    </div>

    <el-table
      v-loading="loading"
      :data="candidates"
      class="saas-table"
      row-key="productId"
      max-height="420"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="46" />
      <el-table-column label="产品" min-width="240">
        <template #default="{ row }">
          <div class="cell-main">{{ row.productName }}</div>
          <div class="cell-sub">{{ row.productModel || '—' }} · {{ row.productUnit || '个' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="市场价" width="110" align="right" class-name="tabular-nums">
        <template #default="{ row }">{{ money(row.marketPrice) }}</template>
      </el-table-column>
      <el-table-column label="当前生效价" width="150" align="right">
        <template #default="{ row }">
          <div class="price">{{ money(row.effectivePrice) }}</div>
          <div class="cell-sub">{{ row.effectiveRuleName || '—' }}</div>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>

    <div v-if="!loading && candidates.length === 0" class="empty-hint">
      没有可导入的产品。可能这个客户已经导入了全部公开产品，或者公司产品库还没发布产品。
    </div>

    <template #footer>
      <span class="selected-hint">已选 {{ selectedIds.length }} 个</span>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="importing" @click="handleImport">导入</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import {
  getCompanyProductCandidates,
  importCustomerProducts,
  type CustomerProductVO
} from '@/api/saas/product'

defineOptions({ name: 'SaasProductCustomerStoreImport' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const loading = ref(false)
const importing = ref(false)
const keyword = ref('')
const customerId = ref<string>()
const candidates = ref<CustomerProductVO[]>([])
const selectedIds = ref<string[]>([])

const money = (v: any) => (v == null ? '—' : '¥' + Number(v).toFixed(2))

const loadCandidates = async () => {
  if (!customerId.value) return
  loading.value = true
  try {
    candidates.value =
      (await getCompanyProductCandidates({
        customerId: customerId.value,
        keyword: keyword.value || undefined,
        limit: 200
      })) || []
  } finally {
    loading.value = false
  }
}

const open = async (id?: string) => {
  customerId.value = id
  keyword.value = ''
  candidates.value = []
  selectedIds.value = []
  dialogVisible.value = true
  await loadCandidates()
}
defineExpose({ open })

const handleSelectionChange = (rows: CustomerProductVO[]) => {
  selectedIds.value = rows.map((row) => row.productId as string)
}

const handleImport = async () => {
  if (selectedIds.value.length === 0) {
    message.warning('请先勾选要导入的产品')
    return
  }
  importing.value = true
  try {
    const result: any = await importCustomerProducts(customerId.value as string, selectedIds.value)
    message.success(`导入完成：新增 ${result?.imported ?? 0} 个，跳过 ${result?.skipped ?? 0} 个`)
    dialogVisible.value = false
    emit('success')
  } finally {
    importing.value = false
  }
}
</script>

<style lang="scss" scoped>
.import-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.price {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.empty-hint {
  padding: 16px 4px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.selected-hint {
  margin-right: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
