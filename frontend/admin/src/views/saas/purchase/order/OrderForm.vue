<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="orderId ? '编辑采购单 · ' + (form.orderNo || '') : '新建采购单'"
    width="min(1240px, calc(100vw - 24px))"
    top="5vh"
    :close-on-click-modal="false"
    append-to-body
  >
    <div class="order-editor" v-loading="loading">
      <!-- 表头信息 -->
      <div class="head-row">
        <div class="head-item">
          <span class="lbl">单号</span>
          <span class="no">{{ form.orderNo || '保存后自动生成' }}</span>
        </div>
        <div class="head-item grow">
          <span class="lbl">供应商</span>
          <el-select v-model="form.supplierId" placeholder="选择供应商" filterable class="!w-260px">
            <el-option v-for="s in supplierOptions" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </div>
        <div class="head-item">
          <span class="lbl">入库仓库</span>
          <el-select
            v-model="form.warehouseId"
            placeholder="默认仓"
            filterable
            clearable
            class="!w-180px"
          >
            <el-option v-for="w in warehouseOptions" :key="w.id" :label="w.name" :value="w.id">
              <span>{{ w.name }}</span>
              <span v-if="w.isDefault" class="opt-hint">默认</span>
            </el-option>
          </el-select>
        </div>
        <div class="head-item">
          <span class="lbl">预计到货</span>
          <el-date-picker
            v-model="form.expectDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            class="!w-160px"
          />
        </div>
        <div class="head-item grow">
          <span class="lbl">备注</span>
          <el-input v-model="form.remark" placeholder="选填，例如：分两批到货" maxlength="512" class="grow" />
        </div>
      </div>

      <!-- 左选品 / 右明细 -->
      <div class="body-row">
        <div class="picker">
          <el-input v-model="productKeyword" placeholder="搜索产品名称 / 型号" clearable>
            <template #prefix><Icon icon="ep:search" /></template>
          </el-input>
          <div class="product-grid">
            <div v-for="p in filteredProducts" :key="p.id" class="product-card" @click="addProduct(p)">
              <div class="p-name">{{ p.name }}</div>
              <div class="p-model">{{ p.model || '无型号' }}</div>
              <div class="p-price">
                <span class="p-cost">成本 ¥{{ fmt(p.costPrice ?? p.marketPrice) }}</span>
                <span class="p-unit">/{{ p.unit || '个' }}</span>
              </div>
            </div>
            <el-empty v-if="filteredProducts.length === 0" description="没有匹配的产品" :image-size="60" />
          </div>
        </div>

        <div class="items">
          <div class="items-head">
            <span>采购明细</span>
            <span class="items-count">共 {{ form.items.length }} 行</span>
          </div>
          <el-table :data="form.items" size="small" row-key="uid" max-height="380">
            <el-table-column label="产品" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <div class="p-name">{{ row.productName }}</div>
                <div class="p-model">{{ row.productModel || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="数量" width="110" align="center">
              <template #default="{ row }">
                <el-input-number
                  v-model="row.quantity"
                  :min="1"
                  :max="99999"
                  :controls="false"
                  size="small"
                  class="w-full"
                />
              </template>
            </el-table-column>
            <el-table-column label="批次号" width="140" align="center">
              <template #default="{ row }">
                <el-input
                  v-model="row.batchNo"
                  size="small"
                  maxlength="64"
                  placeholder="启用批次必填"
                  class="w-full"
                />
              </template>
            </el-table-column>
            <el-table-column label="采购单价" width="130" align="center">
              <template #default="{ row }">
                <el-input-number
                  v-model="row.price"
                  :min="0"
                  :precision="2"
                  :controls="false"
                  size="small"
                  class="w-full"
                />
              </template>
            </el-table-column>
            <el-table-column label="金额" width="110" align="right" class-name="tabular-nums">
              <template #default="{ row }">¥{{ fmt(lineAmount(row)) }}</template>
            </el-table-column>
            <el-table-column label="" width="56" align="center">
              <template #default="{ $index }">
                <el-button link type="danger" size="small" @click="removeItem($index)">
                  <Icon icon="ep:delete" />
                </el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty v-if="form.items.length === 0" description="从左侧点产品加入明细" :image-size="70" />
        </div>
      </div>

      <!-- 合计 -->
      <div class="footer-sum">
        <span class="sum-label">采购总额（数量 × 单价，后端保存时重算）</span>
        <span class="sum-value">¥{{ fmt(totalAmount) }}</span>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存采购单</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed, nextTick } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import { getSupplierSimpleList, getOrder, createOrder, updateOrder } from '@/api/saas/purchase'
import { getWarehouseSimpleList } from '@/api/saas/stock'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'SaasPurchaseOrderForm' })

const emit = defineEmits(['success'])
const message = useMessage()
const userStore = useUserStore()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const orderId = ref<number>()
const products = ref<any[]>([])
const supplierOptions = ref<any[]>([])
const warehouseOptions = ref<any[]>([])
const productKeyword = ref('')
let uidSeed = 1

const emptyForm = () => ({
  id: undefined as number | undefined,
  deptId: userStore.getUser.deptId || 101,
  orderNo: '',
  supplierId: undefined as number | undefined,
  warehouseId: undefined as number | undefined,
  expectDate: undefined as string | undefined,
  remark: '',
  items: [] as any[]
})

const form = ref<any>(emptyForm())

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const filteredProducts = computed(() => {
  const kw = productKeyword.value.trim().toLowerCase()
  const active = products.value.filter((p) => p.status === 0 || p.status === undefined)
  if (!kw) return active
  return active.filter(
    (p) =>
      (p.name || '').toLowerCase().includes(kw) ||
      (p.model || '').toLowerCase().includes(kw) ||
      (p.barcode || '').toLowerCase().includes(kw)
  )
})

const lineAmount = (row: any) => Number(row.quantity || 0) * Number(row.price || 0)

const totalAmount = computed(() => form.value.items.reduce((s: number, r: any) => s + lineAmount(r), 0))

const open = async (id?: number) => {
  visible.value = true
  loading.value = true
  form.value = emptyForm()
  productKeyword.value = ''
  try {
    if (products.value.length === 0) {
      products.value = (await getProductSimpleList()) || []
    }
    if (supplierOptions.value.length === 0) {
      supplierOptions.value = (await getSupplierSimpleList()) || []
    }
    if (warehouseOptions.value.length === 0) {
      warehouseOptions.value = (await getWarehouseSimpleList()) || []
    }
    if (id) {
      orderId.value = id
      const d = await getOrder(id)
      form.value = {
        ...emptyForm(),
        id: d.id,
        deptId: d.deptId,
        orderNo: d.orderNo,
        supplierId: d.supplierId,
        warehouseId: d.warehouseId || undefined,
        expectDate: d.expectDate || undefined,
        remark: d.remark || '',
        items: (d.items || []).map((it: any) => ({
          uid: uidSeed++,
          productId: it.productId,
          productName: it.productName,
          productModel: it.productModel,
          unit: it.unit,
          quantity: it.quantity,
          batchNo: it.batchNo || '',
          price: Number(it.price ?? 0)
        }))
      }
      // 编辑的是老单时供应商可能已停用，下拉里没有它，补一条保证正常回显
      if (form.value.supplierId && !supplierOptions.value.some((s) => s.id === form.value.supplierId)) {
        supplierOptions.value.push({
          id: form.value.supplierId,
          name: d.supplierName || '已停用供应商'
        })
      }
    } else {
      orderId.value = undefined
    }
    await nextTick()
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const addProduct = (p: any) => {
  const exists = form.value.items.find((it: any) => it.productId === p.id)
  if (exists) {
    exists.quantity = Number(exists.quantity || 0) + 1
    return
  }
  form.value.items.push({
    uid: uidSeed++,
    productId: p.id,
    productName: p.name,
    productModel: p.model,
    unit: p.unit,
    quantity: 1,
    batchNo: '',
    // 采购价默认取成本价：进货谈判的起点，比市场价更接近真实
    price: Number(p.costPrice ?? p.marketPrice ?? 0)
  })
}

const removeItem = (index: number) => {
  form.value.items.splice(index, 1)
}

const buildPayload = () => ({
  id: orderId.value,
  deptId: form.value.deptId,
  supplierId: form.value.supplierId,
  warehouseId: form.value.warehouseId,
  expectDate: form.value.expectDate,
  remark: form.value.remark,
  items: form.value.items.map((it: any) => ({
    productId: it.productId,
    quantity: Number(it.quantity || 0),
    batchNo: it.batchNo || null,
    price: Number(it.price || 0)
  }))
})

const submit = async () => {
  if (!form.value.supplierId) {
    message.warning('请选择供应商')
    return
  }
  if (form.value.items.length === 0) {
    message.warning('请至少添加一行采购明细')
    return
  }
  if (form.value.items.some((it: any) => !it.quantity || it.quantity < 1)) {
    message.warning('采购数量必须大于 0')
    return
  }
  saving.value = true
  try {
    const payload = buildPayload()
    if (orderId.value) {
      await updateOrder(payload)
      message.success('采购单已更新')
    } else {
      await createOrder(payload)
      message.success('采购单已保存为草稿')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.order-editor {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.head-row {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  padding: 12px 16px;
  background: var(--surface-subtle);
  border: 1px solid var(--color-palette-eceafd);
  border-radius: 8px;

  .head-item {
    display: flex;
    align-items: center;
    gap: 8px;

    &.grow {
      flex: 1;
      min-width: 240px;
    }
  }

  .lbl {
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    white-space: nowrap;
  }

  .no {
    font-size: 13px;
    font-weight: 600;
    color: var(--accent-text);
    font-variant-numeric: tabular-nums;
  }

  .opt-hint {
    float: right;
    margin-left: 12px;
    font-size: 12px;
    color: var(--success-text);
  }

  .grow {
    flex: 1;
  }
}

.body-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.5fr);
  gap: 16px;
  align-items: start;

  @media (max-width: 1100px) {
    grid-template-columns: 1fr;
  }
}

.picker {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 420px;
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 8px;
  overflow-y: auto;
  max-height: 360px;
  padding-right: 4px;
}

.product-card {
  padding: 12px 12px;
  border: 1px solid var(--border-light, var(--color-palette-f2f2f7));
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;

  &:hover {
    border-color: var(--color-palette-2157ac);
    box-shadow: 0 2px 10px rgba(33, 87, 172, 0.12);
  }

  .p-name {
    font-size: 13px;
    font-weight: 500;
    color: var(--text-primary, var(--color-palette-17407f));
    line-height: 1.35;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .p-model {
    font-size: 11px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    margin-top: 4px;
  }

  .p-price {
    margin-top: 8px;
    font-size: 11px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));

    .p-cost {
      color: var(--accent-text);
      font-weight: 600;
      font-variant-numeric: tabular-nums;
    }
  }
}

.items {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  min-height: 420px;
}

.items-head {
  display: flex;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-light, var(--color-palette-f2f2f7));
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));

  .items-count {
    font-weight: 400;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.footer-sum {
  display: flex;
  justify-content: flex-end;
  align-items: baseline;
  gap: 12px;
  padding: 12px 16px;
  background: var(--surface-subtle);
  border: 1px solid var(--color-palette-eceafd);
  border-radius: 8px;

  .sum-label {
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  .sum-value {
    font-size: 20px;
    font-weight: 700;
    color: var(--accent-text);
    font-variant-numeric: tabular-nums;
  }
}

:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 78vh;
  overflow-y: auto;
}
</style>
