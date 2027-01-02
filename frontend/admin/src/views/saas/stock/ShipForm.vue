<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    width="880px"
    :close-on-click-modal="false"
    append-to-body
  >
    <div v-if="head" class="ship-head">
      <div class="head-item"><span class="label">单号</span><b>{{ head.no }}</b></div>
      <div class="head-item"><span class="label">{{ partyLabel }}</span>{{ head.party || '—' }}</div>
      <div class="head-item"><span class="label">仓库</span>{{ head.warehouse || '—' }}</div>
    </div>

    <div class="ship-tip">
      出库会立即扣减库存，<b>不可撤销</b>。启用了 SN 管理的产品必须逐个扫码，
      个数要与数量一致；任何一行失败整张单回滚，库存不会只扣一半。
    </div>

    <el-table v-loading="loading" :data="rows" size="small" max-height="420" class="saas-table">
      <el-table-column label="产品" min-width="180">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div class="cell-sub">{{ row.model || '无型号' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="数量" width="80" align="right">
        <template #default="{ row }"><span class="num">{{ row.quantity }}</span></template>
      </el-table-column>
      <el-table-column label="SN 扫码" min-width="300">
        <template #default="{ row }">
          <el-input
            v-if="row.enableSn"
            v-model="row.codes"
            type="textarea"
            :rows="2"
            size="small"
            :placeholder="`需扫 ${row.quantity} 个 SN，每行一个或用逗号分隔`"
          />
          <span v-else class="cell-sub">该产品不管理 SN</span>
        </template>
      </el-table-column>
      <el-table-column label="已扫" width="80" align="center">
        <template #default="{ row }">
          <span v-if="row.enableSn" :class="countOf(row) === row.quantity ? 'ok' : 'warn'">
            {{ countOf(row) }}/{{ row.quantity }}
          </span>
          <span v-else class="cell-sub">—</span>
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
import { computed, ref } from 'vue'
import {
  getProjectOut,
  getStockSale,
  shipProjectOut,
  shipStockSale,
  type StockSnShipItem
} from '@/api/saas/stock'

/**
 * 出库/出货扫码弹窗（销售单与项目出货单共用）
 *
 * 为什么共用一个组件：两者的出库动作完全同构 —— 逐行扣库存 + 有 SN 的行逐个扫码，
 * 差别只是调哪个接口。写两份的话，将来「SN 个数校验要不要在前端先拦」这种改动
 * 必然只改到其中一份，另一份就成了漏网的入口。
 */
const props = withDefaults(defineProps<{ type?: 'sale' | 'project-out' }>(), { type: 'sale' })

const emit = defineEmits(['success'])
const message = useMessage()

type Row = {
  itemId: number
  name: string
  model?: string
  quantity: number
  enableSn: boolean
  codes: string
}

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const docId = ref<number>()
const rows = ref<Row[]>([])
const head = ref<{ no: string; party: string; warehouse?: string } | null>(null)

const isSale = computed(() => props.type === 'sale')
const dialogTitle = computed(() => (isSale.value ? '销售单出库' : '项目出货'))
const partyLabel = computed(() => (isSale.value ? '客户' : '项目'))

/** SN 输入允许换行、逗号、空格、中文逗号混排：现场用手持扫码枪时格式往往不统一 */
const splitCodes = (text: string) =>
  (text || '')
    .split(/[\s,，;；]+/)
    .map((s) => s.trim())
    .filter((s) => s.length > 0)

const countOf = (row: Row) => splitCodes(row.codes).length

const open = async (id: number) => {
  visible.value = true
  docId.value = id
  head.value = null
  rows.value = []
  loading.value = true
  try {
    if (isSale.value) {
      const data: any = await getStockSale(id)
      head.value = {
        no: data.orderNo,
        party: data.customerName,
        warehouse: data.warehouseName
      }
      rows.value = (data.items || []).map((item: any) => ({
        itemId: item.id,
        name: item.productName || '产品 #' + item.productId,
        model: item.productModel,
        quantity: item.quantity,
        enableSn: !!item.productEnableSn,
        codes: (item.snCodes || []).join('\n')
      }))
    } else {
      const data: any = await getProjectOut(id)
      head.value = {
        no: data.outNo,
        party: data.projectName,
        warehouse: data.warehouseName
      }
      rows.value = (data.items || []).map((item: any) => ({
        itemId: item.id,
        name: item.productName || '产品 #' + item.productId,
        model: item.productModel,
        quantity: item.quantity,
        enableSn: !!item.productEnableSn,
        codes: (item.snCodes || []).join('\n')
      }))
    }
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const submit = async () => {
  const id = docId.value
  if (id == null) return
  // 先在本地拦一次数量不匹配：后端也会拦，但这里能立刻指出是哪一行
  const wrong = rows.value.find((row) => row.enableSn && countOf(row) !== row.quantity)
  if (wrong) {
    message.error(`「${wrong.name}」需要 ${wrong.quantity} 个 SN，当前扫了 ${countOf(wrong)} 个`)
    return
  }
  const snItems: StockSnShipItem[] = rows.value
    .filter((row) => row.enableSn)
    .map((row) => ({ itemId: row.itemId, snCodes: splitCodes(row.codes) }))

  saving.value = true
  try {
    if (isSale.value) {
      await shipStockSale(id, snItems)
    } else {
      await shipProjectOut(id, snItems)
    }
    message.success(isSale.value ? '已出库，库存已扣减' : '已出货，成本已按当前加权成本快照')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.ship-head {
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

.ship-tip {
  margin-bottom: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--danger-text);
  }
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

.ok {
  color: var(--success-text);
  font-variant-numeric: tabular-nums;
}

.warn {
  color: var(--danger-text);
  font-variant-numeric: tabular-nums;
}

:deep(.el-dialog__body) {
  max-height: 72vh;
  overflow-y: auto;
}
</style>
