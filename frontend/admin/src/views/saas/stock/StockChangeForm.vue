<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="title"
    width="560px"
    :close-on-click-modal="false"
    append-to-body
  >
    <div class="type-banner" :class="'banner-' + type.toLowerCase()">
      {{ desc }}
    </div>

    <el-form ref="formRef" :model="formData" :rules="rules" label-width="96px" v-loading="formLoading">
      <el-form-item label="单据类型">
        <!-- 选项来自后端字典 stock_inout_type（不再硬编码）；切换类型会清空另一类单据专有的字段 -->
        <StockTypeSelect :model-value="type" @change="onTypeChange" />
      </el-form-item>

      <el-form-item :label="type === 'TRANSFER' ? '出库仓' : '仓库'" prop="warehouseId">
        <el-select v-model="formData.warehouseId" placeholder="请选择仓库" filterable class="w-full">
          <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id">
            <span>{{ w.name }}</span>
            <span v-if="w.isDefault" class="opt-hint">默认</span>
          </el-option>
        </el-select>
      </el-form-item>

      <el-form-item v-if="type === 'TRANSFER'" label="入库仓" prop="toWarehouseId">
        <el-select v-model="formData.toWarehouseId" placeholder="请选择入库仓库" filterable class="w-full">
          <el-option
            v-for="w in transferTargets"
            :key="w.id"
            :label="w.name"
            :value="w.id"
          />
        </el-select>
      </el-form-item>

      <el-form-item label="产品" prop="productId">
        <el-select
          v-model="formData.productId"
          placeholder="搜索产品名称 / 型号 / 条码"
          filterable
          class="w-full"
        >
          <el-option
            v-for="p in productList"
            :key="p.id"
            :label="`${p.name}${p.model ? ' · ' + p.model : ''}`"
            :value="p.id"
          />
        </el-select>
      </el-form-item>

      <el-form-item label="数量" prop="quantity">
        <el-input-number
          v-model="formData.quantity"
          :min="1"
          :precision="0"
          :controls="false"
          class="!w-160px"
        />
        <span v-if="currentProduct" class="unit-hint">{{ currentProduct.unit || '个' }}</span>
        <span v-if="showAvailable" class="avail-hint" :class="{ 'avail-low': availableQty === 0 }">
          {{ availableLoading ? '可用量查询中…' : `当前可用 ${availableQty}` }}
        </span>
      </el-form-item>

      <el-form-item v-if="type === 'IN'" label="成本价" prop="costPrice">
        <el-input-number
          v-model="formData.costPrice"
          :min="0"
          :precision="2"
          :controls="false"
          class="!w-160px"
        />
        <span class="unit-hint">元</span>
        <span class="unit-hint">入库后按加权平均重算库存成本</span>
      </el-form-item>

      <el-form-item v-if="type === 'IN'" label="关联采购单" prop="purchaseOrderId">
        <el-select
          v-model="formData.purchaseOrderId"
          placeholder="不关联采购单（仅手工入库）"
          clearable
          filterable
          class="w-full"
        >
          <el-option
            v-for="o in purchaseOrderList"
            :key="o.id"
            :label="`${o.orderNo || ''}${o.supplierName ? ' · ' + o.supplierName : ''}`"
            :value="String(o.id)"
          />
        </el-select>
        <span class="unit-hint">可选：仅列出已审核、待入库的采购单；不选即为手工入库</span>
      </el-form-item>

      <el-form-item v-if="type === 'PICKOUT'" label="项目编号" prop="projectId">
        <el-input v-model.number="formData.projectId" placeholder="领料归属的项目 ID" class="!w-200px" />
        <span class="unit-hint">流水单据号会记成 PRJ-项目编号</span>
      </el-form-item>

      <el-form-item label="批次号" prop="batchNo">
        <el-input v-model="formData.batchNo" placeholder="可留空，表示不分批次" maxlength="64" />
        <span v-if="batchRequired" class="req-hint">
          该产品启用了批次管理，必须填批次号，否则事后无法按批次追溯
        </span>
      </el-form-item>

      <el-form-item v-if="showSource" label="来源类型" prop="sourceType">
        <el-select
          v-model="formData.sourceType"
          placeholder="手工录入"
          clearable
          class="!w-200px"
          @change="onSourceTypeChange"
        >
          <el-option label="采购入库" :value="1" />
          <el-option label="项目领料" :value="2" />
          <el-option label="仓间调拨" :value="3" />
          <el-option label="盘点调整" :value="4" />
          <el-option label="其他" :value="5" />
        </el-select>
        <span class="unit-hint">留空表示手工录入，不挂任何上游单据</span>
      </el-form-item>

      <el-form-item v-if="showSource && formData.sourceType" label="来源单号" prop="bizNo">
        <el-input
          v-model="formData.bizNo"
          :placeholder="sourceNoPlaceholder"
          maxlength="64"
          clearable
        />
        <span class="unit-hint">{{ sourceNoHint }}</span>
      </el-form-item>

      <el-form-item label="备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="2" maxlength="200" placeholder="用途说明，比如「大锅小区二期补货」" />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, computed, watch } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import {
  getWarehouseSimpleList,
  getBalancePage,
  stockIn,
  stockOut,
  stockTransfer,
  stockPickout,
  STOCK_CHANGE_TYPE,
  type StockChangeReq
} from '@/api/saas/stock'
import { getOrderPage } from '@/api/saas/purchase'
import StockTypeSelect from './StockTypeSelect.vue'

defineOptions({ name: 'StockChangeForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const type = ref<'IN' | 'OUT' | 'TRANSFER' | 'PICKOUT'>('IN')
const formRef = ref()

const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
/** 可关联的采购单：已审核（status=3）、待入库 */
const purchaseOrderList = ref<any[]>([])
const availableQty = ref(0)
const availableLoading = ref(false)

/** 切换类型只重算可用量：另一类单据专有的字段在 submitForm 里已按类型统一剥掉 */
const onTypeChange = (value: string) => {
  type.value = value as 'IN' | 'OUT' | 'TRANSFER' | 'PICKOUT'
  // 关联采购单仅入库有效，切到其它单据先清掉，避免脏参数随表单提交
  if (value !== 'IN') formData.value.purchaseOrderId = undefined
  loadAvailable()
}

const title = computed(() => STOCK_CHANGE_TYPE[type.value].title)
const desc = computed(() => STOCK_CHANGE_TYPE[type.value].desc)

/** 只有「减库存」的三个动作需要先看可用量，入库不需要 */
const showAvailable = computed(() => type.value !== 'IN')

/** 调拨/领料的来源类型由后端按动作固定写入，不用让用户再选一遍 */
const showSource = computed(() => type.value === 'IN' || type.value === 'OUT')

const currentProduct = computed(() => productList.value.find((p) => p.id === formData.value.productId))

/**
 * 产品启用了批次管理就必须填批次号
 *
 * 库存余额按「仓库 + 产品 + 批次」分行，不填批次会落到「不分批次」那一行，
 * 和批次行混在一起，事后分不出哪批货出给了谁。
 */
const batchRequired = computed(() => currentProduct.value?.enableBatch === true)

const SOURCE_NO_PLACEHOLDER: Record<number, string> = {
  1: '采购单号，例如 CGyyyyMMdd0001',
  2: 'PRJ-项目编号，留空则按项目自动生成',
  3: '调拨单号，可留空自动生成',
  4: '盘点单号，可留空',
  5: '上游单据号，可留空'
}

const SOURCE_NO_HINT: Record<number, string> = {
  1: '从「采购管理 → 采购单」抄单号，查账时能一路追回这张采购单',
  2: '领料建议直接用 PRJ-项目编号，与库存模块的领料单保持一致',
  3: '调拨通常由库存模块直接发起，手工补录才需要填',
  4: '盘点差异调整，建议写清盘点批次或日期',
  5: '其他来源，写清单据号方便日后对账'
}

const sourceNoPlaceholder = computed(
  () => SOURCE_NO_PLACEHOLDER[formData.value.sourceType ?? 0] || '来源单据号'
)
const sourceNoHint = computed(() => SOURCE_NO_HINT[formData.value.sourceType ?? 0] || '')

/** 换来源类型就清掉上一种类型的单号，否则容易把采购单号带到项目领料上 */
const onSourceTypeChange = () => {
  formData.value.bizNo = ''
}

/** 调拨时入库仓不能和出库仓相同，前端先把同仓的选项过滤掉，省一次后端报错 */
const transferTargets = computed(() =>
  warehouseList.value.filter((w) => w.id !== formData.value.warehouseId)
)

const emptyForm = (): StockChangeReq => ({
  warehouseId: undefined as any,
  toWarehouseId: undefined,
  productId: undefined as any,
  quantity: 1,
  costPrice: undefined,
  projectId: undefined,
  batchNo: '',
  bizNo: '',
  sourceType: undefined,
  purchaseOrderId: undefined,
  remark: ''
})

/** 拉取已审核、待入库的采购单供关联；失败留空，不阻塞入库弹窗 */
async function loadPurchaseOrders() {
  try {
    const data = await getOrderPage({ pageNo: 1, pageSize: 50, status: 3 })
    purchaseOrderList.value = data?.list || []
  } catch {
    purchaseOrderList.value = []
  }
}

const formData = ref<StockChangeReq>(emptyForm())

const rules = computed(() => {
  const base: Record<string, any> = {
    warehouseId: [{ required: true, message: '请选择仓库', trigger: 'change' }],
    productId: [{ required: true, message: '请选择产品', trigger: 'change' }],
    quantity: [{ required: true, message: '数量不能为空', trigger: 'blur' }]
  }
  if (type.value === 'TRANSFER') {
    base.toWarehouseId = [{ required: true, message: '请选择入库仓库', trigger: 'change' }]
  }
  if (type.value === 'IN') {
    base.costPrice = [{ required: true, message: '入库必须填成本价', trigger: 'blur' }]
  }
  if (type.value === 'PICKOUT') {
    base.projectId = [{ required: true, message: '领料必须指定项目', trigger: 'blur' }]
  }
  if (batchRequired.value) {
    base.batchNo = [{ required: true, message: '该产品启用了批次管理，请填写批次号', trigger: 'blur' }]
  }
  return base
})

/** 查可用量：按仓库 + 产品合并所有批次行的可用数 */
const loadAvailable = async () => {
  if (!showAvailable.value || !formData.value.warehouseId || !formData.value.productId) {
    availableQty.value = 0
    return
  }
  availableLoading.value = true
  try {
    const data = await getBalancePage({
      pageNo: 1,
      pageSize: 50,
      warehouseId: formData.value.warehouseId,
      productId: formData.value.productId
    })
    availableQty.value = (data.list || []).reduce(
      (sum: number, row: any) => sum + (row.availableQty || 0),
      0
    )
  } finally {
    availableLoading.value = false
  }
}

watch(
  () => [formData.value.warehouseId, formData.value.productId, type.value],
  () => loadAvailable()
)

const open = async (changeType: 'IN' | 'OUT' | 'TRANSFER' | 'PICKOUT', preset?: Partial<StockChangeReq>) => {
  type.value = changeType
  dialogVisible.value = true
  formData.value = { ...emptyForm(), ...preset }
  availableQty.value = 0
  formRef.value?.clearValidate()
  if (!warehouseList.value.length || !productList.value.length) {
    const [warehouses, products] = await Promise.all([
      getWarehouseSimpleList(),
      getProductSimpleList()
    ])
    warehouseList.value = warehouses || []
    productList.value = products || []
  }
  // 没预置仓库时默认选默认仓，仓管员最常用的就是它
  if (!formData.value.warehouseId) {
    const defaultWarehouse = warehouseList.value.find((w) => w.isDefault)
    formData.value.warehouseId = defaultWarehouse?.id || warehouseList.value[0]?.id
  }
  if (changeType === 'IN') loadPurchaseOrders()
  loadAvailable()
}
defineExpose({ open })

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  formLoading.value = true
  try {
    const payload: StockChangeReq = { ...formData.value }
    // 非对应类型的字段清掉，避免后端拿到脏参数（比如入库带了 toWarehouseId）
    if (type.value !== 'TRANSFER') payload.toWarehouseId = undefined
    if (type.value !== 'PICKOUT') payload.projectId = undefined
    if (type.value !== 'IN') payload.costPrice = undefined
    // 关联采购单仅入库有效；ID 按原值透传（雪花 ID 不做 Number()），未选则不传
    if (type.value !== 'IN') {
      payload.purchaseOrderId = undefined
    } else if (payload.purchaseOrderId === '' || payload.purchaseOrderId == null) {
      payload.purchaseOrderId = undefined
    }
    // 调拨/领料的来源类型由后端按动作写死，前端传了也没用，清掉免得两边不一致
    if (!showSource.value) {
      payload.sourceType = undefined
      payload.bizNo = undefined
    }
    switch (type.value) {
      case 'IN':
        await stockIn(payload)
        break
      case 'OUT':
        await stockOut(payload)
        break
      case 'TRANSFER':
        await stockTransfer(payload)
        break
      case 'PICKOUT':
        await stockPickout(payload)
        break
    }
    message.success(`${title.value}成功`)
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.type-banner {
  margin-bottom: 16px;
  padding: 12px 16px;
  border-radius: 8px;
  font-size: 13px;
  background: var(--surface-subtle);
  border: 1px dashed var(--color-palette-d8d6f5);
  color: var(--text-regular, var(--color-palette-4a4a5c));
}

.banner-out,
.banner-pickout {
  background: var(--state-warning-bg);
  border-color: var(--color-palette-fde3c4);
}

.banner-transfer {
  background: var(--state-info-bg);
  border-color: var(--color-palette-d6e2fb);
}

.unit-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.avail-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--success-text);
}

.avail-low {
  color: var(--danger-text);
}

.req-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--danger-text);
}

.opt-hint {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--success-text);
}

:deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}
</style>
