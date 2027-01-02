<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    title="批量改价"
    width="900px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      title="改价前先预览差异；低于成本、击穿最低零售价或公共库只读产品会被自动跳过并标记原因。"
      class="mb-12px"
    />
    <el-form :model="form" label-width="92px" inline>
      <el-form-item label="关键词">
        <el-input v-model="form.keyword" placeholder="名称/型号/条码/拼音" clearable class="!w-210px" />
      </el-form-item>
      <el-form-item label="类别">
        <el-select v-model="form.categoryId" placeholder="全部" clearable class="!w-150px">
          <el-option v-for="c in categoryList" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="品牌">
        <el-select v-model="form.brandId" placeholder="全部" clearable class="!w-150px">
          <el-option v-for="b in brandList" :key="b.id" :label="b.name" :value="b.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="系列">
        <el-select v-model="form.seriesId" placeholder="全部" clearable class="!w-150px">
          <el-option v-for="s in seriesList" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="form.status" placeholder="不限" clearable class="!w-120px">
          <el-option label="有效" :value="0" />
          <el-option label="失效" :value="1" />
        </el-select>
      </el-form-item>
    </el-form>

    <el-divider content-position="left">改价规则</el-divider>
    <el-form :model="form" label-width="92px" inline>
      <el-form-item label="改价字段" required>
        <el-select v-model="form.priceField" class="!w-160px">
          <el-option label="市场价" value="marketPrice" />
          <el-option label="最低零售价" value="minRetailPrice" />
          <el-option label="等级基准价" value="levelBasePrice" />
          <el-option label="成本价" value="costPrice" />
        </el-select>
      </el-form-item>
      <el-form-item label="调整方式" required>
        <el-select v-model="form.mode" class="!w-170px">
          <el-option label="设为固定值" value="fixed" />
          <el-option label="按原价百分比" value="percent" />
          <el-option label="增减固定金额" value="delta" />
        </el-select>
      </el-form-item>
      <el-form-item :label="valueLabel" required>
        <el-input-number v-model="form.value" :precision="2" :step="10" controls-position="right" class="!w-160px" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" placeholder="改价原因（可选）" maxlength="200" class="!w-260px" />
      </el-form-item>
    </el-form>
    <div class="mode-tip">{{ modeTip }}</div>

    <div class="action-row">
      <el-button type="primary" :loading="loading" :disabled="!hasScope" @click="handlePreview">
        预览差异
      </el-button>
      <el-button
        type="danger"
        :loading="loading"
        :disabled="!result || result.validCount === 0"
        @click="handleApply"
      >
        确认改价（{{ result?.validCount ?? 0 }} 个可改）
      </el-button>
      <span v-if="result" class="summary">
        共 {{ result.total }} 个 · 可改 {{ result.validCount }} · 跳过 {{ result.blockedCount }}
      </span>
      <span v-else-if="!hasScope" class="summary warn">请至少填写一个筛选条件（关键词/类别/品牌/系列）</span>
    </div>

    <el-table v-if="result" :data="result.rows" max-height="320" size="small" class="mt-12px">
      <el-table-column label="产品" min-width="200">
        <template #default="{ row }">
          <b>{{ row.productName }}</b>
          <span class="sub">{{ row.model || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="原价" width="100" align="right">
        <template #default="{ row }">{{ fmt(row.oldValue) }}</template>
      </el-table-column>
      <el-table-column label="新价" width="100" align="right">
        <template #default="{ row }">
          <span :class="row.valid ? 'new-ok' : 'new-block'">{{ fmt(row.newValue) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="结果" min-width="150">
        <template #default="{ row }">
          <el-tag v-if="row.valid" size="small" type="success">可改</el-tag>
          <span v-else class="block-reason">{{ row.reason || '校验未通过' }}</span>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>
    <div v-if="applyResult" class="apply-result">
      批次 {{ applyResult.batchId }} 已生效 {{ applyResult.appliedCount }} 个，跳过 {{ applyResult.blockedCount }} 个
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, computed } from 'vue'
import {
  previewBulkPrice,
  applyBulkPrice,
  type ProductBulkPriceReqVO,
  type ProductBulkPriceRespVO
} from '@/api/saas/product'

defineOptions({ name: 'ProductBulkPriceDialog' })

const props = defineProps<{
  queryParams?: any
  seriesList?: any[]
  brandList?: any[]
  categoryList?: any[]
}>()
const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const result = ref<ProductBulkPriceRespVO | null>(null)
const applyResult = ref<ProductBulkPriceRespVO | null>(null)

const form = reactive<any>({
  keyword: undefined,
  categoryId: undefined,
  brandId: undefined,
  seriesId: undefined,
  status: undefined,
  priceField: 'marketPrice',
  mode: 'percent',
  value: 100,
  remark: ''
})

const hasScope = computed(
  () => !!(form.keyword?.trim() || form.categoryId || form.brandId || form.seriesId)
)

const valueLabel = computed(() => {
  if (form.mode === 'fixed') return '目标价'
  if (form.mode === 'percent') return '比例(%)'
  return '增减金额'
})

const modeTip = computed(() => {
  if (form.mode === 'fixed') return '把范围内产品的该价格字段统一设为上面的目标价。'
  if (form.mode === 'percent') return '按原价百分比计算：100 表示不变，90 表示打九折，110 表示上调 10%。'
  return '在原价基础上增减固定金额，例如填 -10 表示下调 10 元。'
})

const open = () => {
  visible.value = true
  result.value = null
  applyResult.value = null
  const q = props.queryParams || {}
  form.keyword = q.keyword || q.name || q.model || q.barcode || undefined
  form.categoryId = q.categoryId || undefined
  form.brandId = q.brandId || undefined
  form.seriesId = q.seriesId || undefined
  form.status = q.status ?? undefined
}

const buildPayload = (): ProductBulkPriceReqVO => ({
  keyword: form.keyword?.trim() || undefined,
  categoryId: form.categoryId || undefined,
  brandId: form.brandId || undefined,
  seriesId: form.seriesId || undefined,
  status: form.status ?? undefined,
  priceField: form.priceField,
  mode: form.mode,
  value: Number(form.value),
  remark: form.remark || undefined
})

const handlePreview = async () => {
  if (!hasScope.value) return
  loading.value = true
  try {
    result.value = await previewBulkPrice(buildPayload())
    applyResult.value = null
  } finally {
    loading.value = false
  }
}

const handleApply = async () => {
  if (!hasScope.value) return
  await message.confirm(
    `确认对 ${result.value?.validCount ?? 0} 个产品执行改价吗？该操作会写入审计记录并可追溯。`
  )
  loading.value = true
  try {
    const res = await applyBulkPrice(buildPayload())
    applyResult.value = res
    result.value = res
    message.success(`改价完成：生效 ${res.appliedCount} 个，跳过 ${res.blockedCount} 个`)
    emit('success')
  } finally {
    loading.value = false
  }
}

const fmt = (v: any) => (v == null ? '—' : Number(v).toFixed(2))

defineExpose({ open })
</script>

<style scoped>
.mode-tip {
  margin: -6px 0 10px 2px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
.action-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.summary {
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
}
.summary.warn {
  color: var(--el-color-warning);
}
.sub {
  margin-left: 6px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
.new-ok {
  font-weight: 600;
  color: var(--el-color-success);
}
.new-block {
  color: var(--el-color-danger);
  text-decoration: line-through;
}
.block-reason {
  font-size: 12px;
  color: var(--el-color-danger);
}
.apply-result {
  margin-top: 10px;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--el-color-success);
  background: var(--el-color-success-light-9);
  border-radius: 6px;
}
.mb-12px { margin-bottom: 12px; }
.mt-12px { margin-top: 12px; }
</style>