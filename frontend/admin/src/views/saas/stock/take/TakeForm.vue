<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    title="盘点录入"
    width="1000px"
    :close-on-click-modal="false"
    append-to-body
  >
    <div v-if="detail" class="take-head">
      <div class="head-item">
        <span class="label">盘点单号</span><b>{{ detail.takeNo }}</b>
      </div>
      <div class="head-item">
        <span class="label">仓库</span>{{ detail.warehouseName || '—' }}
      </div>
      <div class="head-item">
        <span class="label">状态</span>
        <el-tag :type="statusTag" effect="light" round>
          {{ detail.statusLabel || STOCK_TAKE_STATUS[detail.status]?.label }}
        </el-tag>
      </div>
      <div class="head-item">
        <span class="label">经办人</span>{{ detail.operatorName || '—' }}
      </div>
    </div>

    <div v-if="!readonly" class="take-tip">
      逐行录入实盘数量，差异实时计算（差异 = 实盘 − 账面）。只提交改动过的行；
      全部录完才能提交审核，漏录的行审核时会被当成「没盘」。
    </div>
    <div v-else class="take-tip readonly-tip">
      当前状态为只读：已提交审核的单据不能再改实盘数量。
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      size="small"
      max-height="420"
      row-key="id"
      class="saas-table"
    >
      <el-table-column label="产品" min-width="190">
        <template #default="{ row }">
          <div class="cell-main">{{ row.productName || '产品 #' + row.productId }}</div>
          <div class="cell-sub">
            {{ row.productModel || '无型号' }}
            <span v-if="row.productUnit"> · {{ row.productUnit }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="批次" width="110" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="cell-sub">{{ row.batchNo || '不分批次' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="账面" width="84" align="right">
        <template #default="{ row }">
          <span class="num">{{ row.bookQty }}</span>
        </template>
      </el-table-column>
      <el-table-column label="实盘" width="132" align="center">
        <template #default="{ row }">
          <el-input-number
            v-if="!readonly"
            v-model="row.actualQty"
            :min="0"
            :precision="0"
            :controls="false"
            size="small"
            placeholder="未盘"
            class="!w-100px"
          />
          <span v-else class="num">{{ row.actualQty ?? '未盘' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="差异" width="96" align="right">
        <template #default="{ row }">
          <span v-if="diffOf(row) === null" class="cell-sub">未盘</span>
          <span v-else-if="diffOf(row) === 0" class="cell-sub">0</span>
          <span v-else :class="diffOf(row)! > 0 ? 'profit' : 'loss'">
            {{ diffOf(row)! > 0 ? '+' : '' }}{{ diffOf(row) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="成本价" width="96" align="right">
        <template #default="{ row }">
          <span class="num">{{ money(row.costPrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="差异金额" width="112" align="right">
        <template #default="{ row }">
          <span :class="amountOf(row).sign === 0 ? 'cell-sub' : amountOf(row).sign > 0 ? 'profit' : 'loss'">
            {{ amountOf(row).text }}
          </span>
        </template>
      </el-table-column>
      <el-table-column v-if="!readonly" label="差异原因" min-width="150">
        <template #default="{ row }">
          <el-input
            v-model="row.remark"
            size="small"
            maxlength="60"
            placeholder="可留空"
          />
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>

    <div class="take-total">
      <span>已盘 <b>{{ counted }}</b> / {{ rows.length }} 行</span>
      <span v-if="summary.profitQty" class="profit">
        盘盈 {{ summary.profitQty }} 件 / {{ money(summary.profitAmount) }}
      </span>
      <span v-if="summary.lossQty" class="loss">
        盘亏 {{ summary.lossQty }} 件 / {{ money(summary.lossAmount) }}
      </span>
      <span v-if="summary.uncounted" class="warn">未录入 {{ summary.uncounted }} 行</span>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button
        v-if="!readonly"
        :loading="saving"
        @click="save(false)"
        v-hasPermi="['saas:stock:take:update']"
      >
        保存实盘数
      </el-button>
      <el-button
        v-if="!readonly"
        type="primary"
        :loading="saving"
        @click="save(true)"
        v-hasPermi="['saas:stock:take:submit']"
      >
        保存并提交审核
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import {
  getStockTake,
  saveStockTakeQty,
  submitStockTake,
  STOCK_TAKE_STATUS,
  type StockTakeVO,
  type StockTakeItemVO
} from '@/api/saas/stock'

defineOptions({ name: 'StockTakeForm' })

const emit = defineEmits(['success'])
const message = useMessage()

/** 行上的本地状态：actualQty 为 null 表示还没盘，origin* 用于判断脏行 */
type Row = StockTakeItemVO & { originActualQty: number | null; originRemark: string }

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const readonly = ref(true)
const detail = ref<StockTakeVO | null>(null)
const rows = ref<Row[]>([])

const statusTag = computed(() =>
  detail.value ? STOCK_TAKE_STATUS[detail.value.status]?.type || 'info' : 'info'
)

const open = async (id: number, ro: boolean) => {
  visible.value = true
  readonly.value = ro
  await load(id)
}
defineExpose({ open })

const load = async (id: number) => {
  loading.value = true
  try {
    const data = (await getStockTake(id)) as StockTakeVO
    detail.value = data
    // 只有草稿/盘点中才允许改：光靠调用方传 readonly 不够，状态在这里再判一次
    readonly.value = readonly.value || !(data.status === 1 || data.status === 2)
    rows.value = (data.items || []).map((item) => ({
      ...item,
      // el-input-number 的 v-model 用 undefined 会显示成 0，必须统一成 null 才能显示「未盘」占位
      actualQty: item.actualQty == null ? null : item.actualQty,
      originActualQty: item.actualQty == null ? null : item.actualQty,
      originRemark: item.remark || ''
    }))
  } finally {
    loading.value = false
  }
}

/** 差异 = 实盘 − 账面；未盘返回 null，用来和「差异为 0」区分开 */
const diffOf = (row: Row): number | null => {
  if (row.actualQty == null) return null
  return Number(row.actualQty) - Number(row.bookQty || 0)
}

/** 差异金额：正数盘盈、负数盘亏，前端只做展示，落库以服务端算的为准 */
const amountOf = (row: Row) => {
  const diff = diffOf(row)
  if (diff == null || diff === 0) return { sign: 0, text: '0.00' }
  const amount = diff * Number(row.costPrice || 0)
  return { sign: amount, text: Math.abs(amount).toFixed(2) }
}

const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))

const counted = computed(() => rows.value.filter((row) => row.actualQty != null).length)

const summary = computed(() => {
  let profitQty = 0
  let lossQty = 0
  let profitAmount = 0
  let lossAmount = 0
  let uncounted = 0
  rows.value.forEach((row) => {
    const diff = diffOf(row)
    if (diff == null) {
      uncounted++
      return
    }
    const amount = Math.abs(diff * Number(row.costPrice || 0))
    if (diff > 0) {
      profitQty += diff
      profitAmount += amount
    } else if (diff < 0) {
      lossQty += -diff
      lossAmount += amount
    }
  })
  return { profitQty, lossQty, profitAmount, lossAmount, uncounted }
})

/** 只提交改动过的行；未盘的行（actualQty 为 null）服务端不接受，这里直接跳过 */
const isDirty = (row: Row) =>
  row.actualQty != null &&
  (row.actualQty !== row.originActualQty || (row.remark || '') !== row.originRemark)

const save = async (andSubmit: boolean) => {
  const take = detail.value
  if (!take) return
  const dirty = rows.value.filter(isDirty)
  if (andSubmit && dirty.length === 0 && summary.value.uncounted > 0) {
    message.error(`还有 ${summary.value.uncounted} 行未录入实盘数量`)
    return
  }
  saving.value = true
  try {
    if (dirty.length) {
      await saveStockTakeQty({
        takeId: take.id,
        items: dirty.map((row) => ({
          itemId: row.id,
          actualQty: Number(row.actualQty),
          remark: row.remark || undefined
        }))
      })
    }
    if (andSubmit) {
      await submitStockTake(take.id)
      message.success('已提交审核')
      visible.value = false
    } else {
      message.success(dirty.length ? `已保存 ${dirty.length} 行实盘数` : '没有改动的行')
    }
    await load(take.id)
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.take-head {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  padding: 12px 16px;
  margin-bottom: 12px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px dashed var(--color-palette-d8d6f5);
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
}

.head-item {
  display: flex;
  align-items: center;
  gap: 8px;

  .label {
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.take-tip {
  margin-bottom: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.readonly-tip {
  color: var(--color-palette-d97706);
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

.num {
  font-variant-numeric: tabular-nums;
}

.profit {
  color: var(--success-text);
  font-variant-numeric: tabular-nums;
}

.loss {
  color: var(--danger-text);
  font-variant-numeric: tabular-nums;
}

.warn {
  color: var(--color-palette-d97706);
}

.take-total {
  display: flex;
  gap: 24px;
  margin-top: 12px;
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--surface-subtle);
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4a4a5c));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

:deep(.el-dialog__body) {
  max-height: 72vh;
  overflow-y: auto;
}
</style>
