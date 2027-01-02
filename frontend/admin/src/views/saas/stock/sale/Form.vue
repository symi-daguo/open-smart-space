<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="title"
    width="1080px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      :disabled="readonly"
      label-width="88px"
      v-loading="loading"
    >
      <el-row :gutter="12">
        <el-col :span="8">
          <el-form-item label="客户" prop="customerId">
            <el-select
              v-model="form.customerId"
              placeholder="输入客户名称搜索"
              filterable
              remote
              clearable
              :remote-method="searchCustomer"
              :loading="customerLoading"
              class="w-full"
              @change="onCustomerChange"
            >
              <el-option v-for="c in customerList" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="出库仓库" prop="warehouseId">
            <el-select v-model="form.warehouseId" placeholder="请选择仓库" filterable class="w-full">
              <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="下单时间">
            <el-date-picker
              v-model="form.orderTime"
              type="datetime"
              placeholder="默认当前时间"
              value-format="YYYY-MM-DD HH:mm:ss"
              class="w-full"
            />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="12">
        <el-col :span="16">
          <el-form-item label="收货地址">
            <el-input v-model="form.receiveAddress" maxlength="120" placeholder="如：大锅小区 3-1801" />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="优惠金额">
            <el-input-number
              v-model="form.discountAmount"
              :min="0"
              :max="totalAmount"
              :precision="2"
              :controls="false"
              class="w-full"
            />
            <div v-if="discountOver" class="discount-warn">
              优惠金额不能超过订单金额 ￥{{ money(totalAmount) }}，否则保存会被后端拒绝
            </div>
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="1" maxlength="200" />
      </el-form-item>
    </el-form>

    <el-table :data="form.items" size="small" class="saas-table" max-height="320">
      <el-table-column label="产品" min-width="220">
        <template #default="{ row }">
          <el-select
            v-if="!readonly"
            v-model="row.productId"
            placeholder="搜索产品名称 / 型号"
            filterable
            remote
            :remote-method="searchProduct"
            :loading="productLoading"
            class="w-full"
          >
            <el-option
              v-for="p in productList"
              :key="p.id"
              :label="`${p.name}${p.model ? ' · ' + p.model : ''}`"
              :value="p.id"
            />
          </el-select>
          <span v-else>{{ row.productName || '#' + row.productId }}</span>
          <div v-if="row.snCodes?.length" class="cell-sub">SN：{{ row.snCodes.join(', ') }}</div>
        </template>
      </el-table-column>
      <el-table-column label="批次" width="120">
        <template #default="{ row }">
          <el-input v-model="row.batchNo" size="small" :disabled="readonly" placeholder="可空" />
        </template>
      </el-table-column>
      <el-table-column label="数量" width="110" align="center">
        <template #default="{ row }">
          <el-input-number
            v-model="row.quantity"
            :min="1"
            :precision="0"
            :controls="false"
            :disabled="readonly"
            size="small"
            class="!w-85px"
          />
        </template>
      </el-table-column>
      <el-table-column label="单价" width="120" align="center">
        <template #default="{ row }">
          <el-input-number
            v-model="row.price"
            :min="0"
            :precision="2"
            :controls="false"
            :disabled="readonly || row.gift"
            size="small"
            class="!w-95px"
          />
        </template>
      </el-table-column>
      <el-table-column label="赠品" width="70" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.gift" :disabled="readonly" @change="onGiftChange(row)" />
        </template>
      </el-table-column>
      <el-table-column label="金额" width="110" align="right">
        <template #default="{ row }"><span class="num">{{ money(amountOf(row)) }}</span></template>
      </el-table-column>
      <el-table-column v-if="!readonly" label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="removeRow($index)">删除</el-button>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>

    <div v-if="!readonly" class="mt-8px">
      <el-button plain size="small" @click="addRow"><Icon icon="ep:plus" /> 添加一行</el-button>
    </div>

    <div class="totals">
      <span>共 <b>{{ form.items.length }}</b> 行 / <b>{{ totalQty }}</b> 件</span>
      <span>金额合计 <b class="num">￥{{ money(totalAmount) }}</b></span>
      <span>优惠 <b class="num">￥{{ money(form.discountAmount) }}</b></span>
      <span class="actual">实收 <b class="num">￥{{ money(actualAmount) }}</b></span>
    </div>

    <template #footer>
      <el-button @click="visible = false">{{ readonly ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!readonly" type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import { getCustomerPage } from '@/api/saas/customer'
import {
  createStockSale,
  getStockSale,
  getWarehouseSimpleList,
  updateStockSale,
  type StockSaleSaveReq
} from '@/api/saas/stock'

/**
 * 销售单表单（新建 / 编辑 / 详情共用）
 *
 * 金额只在这里**展示**，落库以服务端算的为准：
 * 前端算的合计一旦和后端不一致，单据上就会出现「实收和明细对不上」，
 * 这种差异事后没人能判断是算错了还是改了价。
 */
defineOptions({ name: 'SaasStockSaleForm' })

const emit = defineEmits(['success'])
const message = useMessage()

type Row = {
  productId?: number
  productName?: string
  batchNo?: string
  quantity: number
  price: number
  gift: boolean
  snCodes?: string[]
  remark?: string
}

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const readonly = ref(false)
const formRef = ref()
const customerList = ref<any[]>([])
const customerLoading = ref(false)
const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
const productLoading = ref(false)

const emptyForm = () => ({
  id: undefined as number | undefined,
  orderNo: '',
  customerId: undefined as number | undefined,
  receiveAddress: '',
  warehouseId: undefined as number | undefined,
  orderTime: undefined as string | undefined,
  discountAmount: 0,
  remark: '',
  items: [] as Row[]
})

const form = ref(emptyForm())

const title = computed(() =>
  form.value.id ? (readonly.value ? '销售单详情 ' : '编辑销售单 ') + form.value.orderNo : '新建销售单'
)

const rules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  warehouseId: [{ required: true, message: '请选择出库仓库', trigger: 'change' }]
}

const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))
const amountOf = (row: Row) => (row.gift ? 0 : Number(row.quantity || 0) * Number(row.price || 0))
const totalAmount = computed(() => form.value.items.reduce((sum, row) => sum + amountOf(row), 0))
const totalQty = computed(() => form.value.items.reduce((sum, row) => sum + Number(row.quantity || 0), 0))
/** 实收不再夹到 0：优惠超过合计时后端会直接拒绝，前端先显示负数让用户看见问题 */
const actualAmount = computed(() => totalAmount.value - Number(form.value.discountAmount || 0))
const discountOver = computed(() => Number(form.value.discountAmount || 0) > totalAmount.value)

const open = async (id?: number, ro = false) => {
  visible.value = true
  readonly.value = ro
  loading.value = true
  form.value = emptyForm()
  formRef.value?.clearValidate()
  try {
    const [warehouses, products] = await Promise.all([
      getWarehouseSimpleList(),
      // 只取首页 50 条：产品库上万条，全量拉回来下拉打不开；选品靠远程搜索
      getProductSimpleList({ limit: 50 })
    ])
    warehouseList.value = warehouses || []
    productList.value = products || []
    if (id) {
      const data: any = await getStockSale(id)
      form.value = {
        id: data.id,
        orderNo: data.orderNo,
        customerId: data.customerId,
        receiveAddress: data.receiveAddress || '',
        warehouseId: data.warehouseId,
        orderTime: data.orderTime,
        discountAmount: Number(data.discountAmount || 0),
        remark: data.remark || '',
        items: (data.items || []).map((item: any) => ({
          productId: item.productId,
          productName: item.productName,
          batchNo: item.batchNo,
          quantity: item.quantity,
          price: Number(item.price || 0),
          gift: !!item.gift,
          snCodes: item.snCodes,
          remark: item.remark
        }))
      }
      // 详情要能看到客户名：列表接口没返回客户对象时先把名字塞进下拉选项
      if (data.customerId && data.customerName) {
        customerList.value = [{ id: data.customerId, name: data.customerName }]
      }
      // 同理：明细里的产品未必在首页 50 条里，补进选项，否则下拉只显示雪花 id
      form.value.items.forEach((row) => {
        if (row.productId && !productList.value.some((p) => p.id === row.productId)) {
          productList.value.push({ id: row.productId, name: row.productName || '#' + row.productId })
        }
      })
    } else {
      const defaultWarehouse = warehouseList.value.find((w) => w.isDefault)
      form.value.warehouseId = defaultWarehouse?.id || warehouseList.value[0]?.id
      addRow()
    }
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

/** 远程搜索产品：服务端按「常用 + id 升序」截断，本地拉 500 条永远看不到新产品 */
const searchProduct = async (keyword: string) => {
  productLoading.value = true
  try {
    const found = (await getProductSimpleList({ keyword, limit: 50 })) || []
    // 已选中的产品要留在选项里，否则搜别的行时这行只剩雪花 id
    const picked = form.value.items
      .map((row) => productList.value.find((p) => p.id === row.productId))
      .filter((p) => !!p)
    productList.value = [...picked, ...found.filter((p) => !picked.some((x: any) => x.id === p.id))]
  } finally {
    productLoading.value = false
  }
}

const searchCustomer = async (keyword: string) => {
  customerLoading.value = true
  try {
    // 纯数字按手机号查：后端 name 走 LOWER(name) LIKE，输手机号永远查不到人
    const kw = (keyword || '').trim()
    const data = await getCustomerPage({
      pageNo: 1,
      pageSize: 30,
      ...(/^\d{6,}$/.test(kw) ? { phone: kw } : { name: kw || undefined })
    })
    customerList.value = data.list || []
  } finally {
    customerLoading.value = false
  }
}

/** 选中客户后顺手带出地址：录单人少打一遍，也就少一个打错的机会 */
const onCustomerChange = (id?: number) => {
  const customer = customerList.value.find((c) => c.id === id)
  if (customer?.address && !form.value.receiveAddress) {
    form.value.receiveAddress = customer.address
  }
}

const addRow = () => {
  form.value.items.push({ quantity: 1, price: 0, gift: false })
}

const removeRow = (index: number) => {
  form.value.items.splice(index, 1)
}

/** 勾上赠品就把单价清零：赠品行的金额必须记 0，但数量照旧扣库存 */
const onGiftChange = (row: Row) => {
  if (row.gift) {
    row.price = 0
  }
}

const submit = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  const items = form.value.items.filter((row) => row.productId)
  if (items.length === 0) {
    message.error('请至少添加一行产品')
    return
  }
  const data: StockSaleSaveReq = {
    id: form.value.id,
    customerId: form.value.customerId as number,
    receiveAddress: form.value.receiveAddress || undefined,
    warehouseId: form.value.warehouseId as number,
    orderTime: form.value.orderTime || undefined,
    discountAmount: Number(form.value.discountAmount || 0),
    remark: form.value.remark || undefined,
    items: items.map((row) => ({
      productId: row.productId as number,
      batchNo: row.batchNo || undefined,
      quantity: Number(row.quantity),
      price: row.gift ? 0 : Number(row.price || 0),
      gift: row.gift,
      remark: row.remark || undefined
    }))
  }
  saving.value = true
  try {
    if (data.id) {
      await updateStockSale(data)
    } else {
      await createStockSale(data)
    }
    message.success(data.id ? '已保存' : '销售单已创建（草稿）')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.totals {
  display: flex;
  justify-content: flex-end;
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

  .actual b {
    color: var(--accent-text);
    font-size: 15px;
  }
}

.num {
  font-variant-numeric: tabular-nums;
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.discount-warn {
  margin-top: 4px;
  font-size: 12px;
  line-height: 16px;
  color: var(--danger-text);
}

:deep(.el-dialog__body) {
  max-height: 74vh;
  overflow-y: auto;
}
</style>
