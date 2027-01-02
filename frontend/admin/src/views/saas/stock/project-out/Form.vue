<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="title"
    width="1000px"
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
        <el-col :span="10">
          <el-form-item label="项目" prop="projectId">
            <el-select
              v-model="form.projectId"
              placeholder="输入项目名搜索"
              filterable
              remote
              clearable
              :remote-method="searchProject"
              :loading="projectLoading"
              class="w-full"
            >
              <el-option v-for="p in projectOptions" :key="p.id" :label="p.name" :value="p.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="7">
          <el-form-item label="出库仓库" prop="warehouseId">
            <el-select v-model="form.warehouseId" placeholder="请选择仓库" filterable class="w-full">
              <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="7">
          <el-form-item label="领用人">
            <el-input v-model="form.receiverName" maxlength="32" placeholder="如：张师傅" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="1" maxlength="200" />
      </el-form-item>
    </el-form>

    <el-table :data="form.items" size="small" class="saas-table" max-height="320">
      <el-table-column label="产品" min-width="230">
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
      <el-table-column label="批次" width="110">
        <template #default="{ row }">
          <el-input v-model="row.batchNo" size="small" :disabled="readonly" placeholder="可空" />
        </template>
      </el-table-column>
      <el-table-column label="数量" width="105" align="center">
        <template #default="{ row }">
          <el-input-number
            v-model="row.quantity"
            :min="1"
            :precision="0"
            :controls="false"
            :disabled="readonly"
            size="small"
            class="!w-80px"
          />
        </template>
      </el-table-column>
      <el-table-column label="施工阶段" width="150">
        <template #default="{ row }">
          <el-select
            v-model="row.stageName"
            size="small"
            clearable
            filterable
            allow-create
            default-first-option
            :disabled="readonly"
            placeholder="选择阶段"
            class="w-full"
          >
            <el-option v-for="s in stageOptions" :key="s" :label="s" :value="s" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="成本价" width="110" align="right">
        <template #default="{ row }">
          <span class="num">{{ money(row.costPrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="成本金额" width="115" align="right">
        <template #default="{ row }">
          <span class="num">{{ money(costOf(row)) }}</span>
        </template>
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

    <div v-if="!readonly" class="mt-8px flex items-center gap-12px">
      <el-button plain size="small" @click="addRow"><Icon icon="ep:plus" /> 添加一行</el-button>
      <span class="text-12px text-[var(--text-secondary)]">成本在出货那一刻按库存加权成本自动快照，这里不用填</span>
    </div>

    <div v-if="readonly && stageCosts.length" class="stage-costs">
      <div class="stage-title">按施工阶段汇总成本</div>
      <div class="stage-row" v-for="item in stageCosts" :key="item.stageName">
        <span class="stage-name">{{ item.stageName }}</span>
        <span class="num">{{ item.quantity }} 件</span>
        <span class="num">￥{{ money(item.amount) }}</span>
      </div>
    </div>

    <div class="totals">
      <span>共 <b>{{ form.items.length }}</b> 行 / <b>{{ totalQty }}</b> 件</span>
      <span class="actual">成本合计 <b class="num">￥{{ money(totalCost) }}</b></span>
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
import { DEFAULT_STAGES, getProjectPage } from '@/api/saas/project'
import {
  createProjectOut,
  getProjectOut,
  getWarehouseSimpleList,
  updateProjectOut,
  type StockProjectOutSaveReq
} from '@/api/saas/stock'

/**
 * 项目出货单表单（新建 / 编辑 / 详情共用）
 *
 * 明细里没有单价：项目出货的金额是**成本**，成本由出库瞬间的库存加权成本决定。
 * 让用户填成本，等于把项目成本交给拍脑袋，核算出来的毛利没有任何意义。
 */
defineOptions({ name: 'SaasStockProjectOutForm' })

const emit = defineEmits(['success'])
const message = useMessage()

type Row = {
  productId?: number
  productName?: string
  batchNo?: string
  quantity: number
  costPrice?: number
  amount?: number
  stageName?: string
  snCodes?: string[]
}

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const readonly = ref(false)
const formRef = ref()
const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
const productLoading = ref(false)
const projectOptions = ref<any[]>([])
const projectLoading = ref(false)
const stageCosts = ref<{ stageName: string; quantity: number; amount: number }[]>([])
const stageOptions = DEFAULT_STAGES

const emptyForm = () => ({
  id: undefined as number | undefined,
  outNo: '',
  projectId: undefined as number | undefined,
  warehouseId: undefined as number | undefined,
  receiverName: '',
  remark: '',
  items: [] as Row[]
})

const form = ref(emptyForm())

const title = computed(() =>
  form.value.id ? (readonly.value ? '项目出货单 ' : '编辑出货单 ') + form.value.outNo : '新建项目出货单'
)

const rules = {
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  warehouseId: [{ required: true, message: '请选择出库仓库', trigger: 'change' }]
}

const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))
const costOf = (row: Row) =>
  row.amount != null ? Number(row.amount) : Number(row.quantity || 0) * Number(row.costPrice || 0)
const totalQty = computed(() => form.value.items.reduce((sum, row) => sum + Number(row.quantity || 0), 0))
const totalCost = computed(() => form.value.items.reduce((sum, row) => sum + costOf(row), 0))

const open = async (id?: number, ro = false) => {
  visible.value = true
  readonly.value = ro
  loading.value = true
  form.value = emptyForm()
  stageCosts.value = []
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
      const data: any = await getProjectOut(id)
      form.value = {
        id: data.id,
        outNo: data.outNo,
        projectId: data.projectId,
        warehouseId: data.warehouseId,
        receiverName: data.receiverName || '',
        remark: data.remark || '',
        items: (data.items || []).map((item: any) => ({
          productId: item.productId,
          productName: item.productName,
          batchNo: item.batchNo,
          quantity: item.quantity,
          costPrice: item.costPrice,
          amount: item.amount,
          stageName: item.stageName,
          snCodes: item.snCodes
        }))
      }
      // 列表接口不返回项目对象，详情要把项目名塞进下拉，否则选择框显示空白
      if (data.projectId && data.projectName) {
        projectOptions.value = [{ id: data.projectId, name: data.projectName }]
      }
      stageCosts.value = data.stageCosts || []
      // 明细里的产品未必在首页 50 条里，补进选项，否则下拉只显示雪花 id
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

const searchProject = async (keyword: string) => {
  projectLoading.value = true
  try {
    const data = await getProjectPage({ pageNo: 1, pageSize: 30, name: keyword || undefined })
    projectOptions.value = data.list || []
  } finally {
    projectLoading.value = false
  }
}

const addRow = () => {
  form.value.items.push({ quantity: 1 })
}

const removeRow = (index: number) => {
  form.value.items.splice(index, 1)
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
  const data: StockProjectOutSaveReq = {
    id: form.value.id,
    projectId: form.value.projectId as number,
    warehouseId: form.value.warehouseId as number,
    receiverName: form.value.receiverName || undefined,
    remark: form.value.remark || undefined,
    items: items.map((row) => ({
      productId: row.productId as number,
      batchNo: row.batchNo || undefined,
      quantity: Number(row.quantity),
      stageName: row.stageName || undefined
    }))
  }
  saving.value = true
  try {
    if (data.id) {
      await updateProjectOut(data)
    } else {
      await createProjectOut(data)
    }
    message.success(data.id ? '已保存' : '出货单已创建（草稿）')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.stage-costs {
  margin-top: 12px;
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px dashed var(--color-palette-d8d6f5);
  font-size: 13px;
}

.stage-title {
  margin-bottom: 8px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.stage-row {
  display: flex;
  gap: 16px;
  color: var(--text-regular, var(--color-palette-4a4a5c));

  .stage-name {
    min-width: 96px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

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

:deep(.el-dialog__body) {
  max-height: 74vh;
  overflow-y: auto;
}
</style>
