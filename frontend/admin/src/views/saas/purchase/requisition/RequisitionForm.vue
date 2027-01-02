<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="formId ? '编辑要货单 · ' + form.reqNo : '新建要货单'"
    width="min(1080px, calc(100vw - 24px))"
    top="6vh"
    :close-on-click-modal="false"
    append-to-body
  >
    <div v-loading="loading" class="req-editor">
      <div class="head-row">
        <div class="head-item">
          <span class="lbl">单号</span>
          <span class="no">{{ form.reqNo || '保存后生成' }}</span>
        </div>
        <div class="head-item grow">
          <span class="lbl required">项目</span>
          <el-select v-model="form.projectId" placeholder="选择项目" filterable class="!w-260px">
            <el-option v-for="p in projectOptions" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </div>
        <div class="head-item grow">
          <span class="lbl">供应商</span>
          <el-select
            v-model="form.supplierId"
            placeholder="可留空，转采购单前补"
            filterable
            clearable
            class="!w-230px"
          >
            <el-option v-for="s in supplierOptions" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </div>
        <div class="head-item">
          <span class="lbl">需求日期</span>
          <el-date-picker
            v-model="form.requireDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            class="!w-150px"
          />
        </div>
      </div>

      <div class="head-row">
        <div class="head-item grow">
          <span class="lbl">备注</span>
          <el-input
            v-model="form.remark"
            placeholder="选填，例如：3 号楼先做水电"
            maxlength="512"
            class="grow"
          />
        </div>
      </div>

      <div class="items">
        <div class="items-head">
          <span>要货明细</span>
          <span class="items-count">共 {{ form.items.length }} 行</span>
        </div>
        <el-table :data="form.items" size="small" row-key="uid" max-height="400">
          <el-table-column label="产品" min-width="260">
            <template #default="{ row }">
              <el-select
                v-model="row.productId"
                placeholder="选择产品"
                filterable
                size="small"
                class="w-full"
                @change="(id: number) => onProductChange(row, id)"
              >
                <el-option v-for="p in productOptions" :key="p.id" :label="p.name" :value="p.id">
                  <span>{{ p.name }}</span>
                  <span class="opt-model">{{ p.model || '' }}</span>
                </el-option>
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="110" align="center">
            <template #default="{ row }">
              <el-input-number v-model="row.quantity" :min="1" :controls="false" size="small" class="w-full" />
            </template>
          </el-table-column>
          <el-table-column label="期望单价" width="130" align="center">
            <template #default="{ row }">
              <el-input-number
                v-model="row.expectPrice"
                :min="0"
                :precision="2"
                :controls="false"
                size="small"
                class="w-full"
              />
            </template>
          </el-table-column>
          <el-table-column label="金额" width="110" align="right">
            <template #default="{ row }">¥{{ money(lineAmount(row)) }}</template>
          </el-table-column>
          <el-table-column label="备注" min-width="150">
            <template #default="{ row }">
              <el-input v-model="row.remark" size="small" placeholder="选填" maxlength="255" />
            </template>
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
        <div class="items-foot">
          <el-button size="small" plain @click="addItem">
            <Icon icon="ep:plus" class="mr-5px" /> 添加一行
          </el-button>
          <span class="sum">
            期望金额合计
            <b>¥{{ money(totalAmount) }}</b>
          </span>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存要货单</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import { getProjectPage } from '@/api/saas/project'
import {
  getSupplierSimpleList,
  getRequisition,
  createRequisition,
  updateRequisition
} from '@/api/saas/purchase'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'SaasPurchaseRequisitionForm' })

const emit = defineEmits(['success'])
const message = useMessage()
const userStore = useUserStore()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const formId = ref<number>()
const projectOptions = ref<any[]>([])
const supplierOptions = ref<any[]>([])
const productOptions = ref<any[]>([])
let uidSeed = 1

const emptyForm = () => ({
  id: undefined as number | undefined,
  deptId: userStore.getUser.deptId as number | undefined,
  reqNo: '',
  projectId: undefined as number | undefined,
  supplierId: undefined as number | undefined,
  requireDate: undefined as string | undefined,
  remark: '',
  items: [] as any[]
})

const form = ref<any>(emptyForm())

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))
const lineAmount = (row: any) => Number(row.quantity || 0) * Number(row.expectPrice || 0)
const totalAmount = computed(() =>
  form.value.items.reduce((sum: number, row: any) => sum + lineAmount(row), 0)
)

const loadOptions = async () => {
  if (projectOptions.value.length === 0) {
    // 项目下拉用分页接口取前 100 条：项目数量远小于产品，够用且不用新增接口
    const data = await getProjectPage({ pageNo: 1, pageSize: 100 })
    projectOptions.value = data.list || []
  }
  if (supplierOptions.value.length === 0) {
    supplierOptions.value = (await getSupplierSimpleList()) || []
  }
  if (productOptions.value.length === 0) {
    productOptions.value = (await getProductSimpleList({ limit: 200 })) || []
  }
}

const open = async (id?: number) => {
  visible.value = true
  loading.value = true
  form.value = emptyForm()
  try {
    await loadOptions()
    if (id) {
      formId.value = id
      const detail = await getRequisition(id)
      form.value = {
        ...emptyForm(),
        id: detail.id,
        deptId: detail.deptId,
        reqNo: detail.reqNo,
        projectId: detail.projectId,
        supplierId: detail.supplierId || undefined,
        requireDate: detail.requireDate || undefined,
        remark: detail.remark || '',
        items: (detail.items || []).map((it: any) => ({
          uid: uidSeed++,
          productId: it.productId,
          productName: it.productName,
          quantity: it.quantity,
          expectPrice: Number(it.expectPrice ?? 0),
          remark: it.remark || ''
        }))
      }
    } else {
      formId.value = undefined
      addItem()
    }
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const onProductChange = (row: any, id: number) => {
  const product = productOptions.value.find((p: any) => p.id === id)
  if (!product) return
  row.productName = product.name
  // 期望单价默认取市场价：要货单是现场的心理价位，不是成本价
  if (!row.expectPrice) {
    row.expectPrice = Number(product.marketPrice || 0)
  }
}

const addItem = () => {
  form.value.items.push({
    uid: uidSeed++,
    productId: undefined,
    quantity: 1,
    expectPrice: 0,
    remark: ''
  })
}

const removeItem = (index: number) => {
  form.value.items.splice(index, 1)
}

const submit = async () => {
  if (!form.value.projectId) {
    message.warning('请选择项目')
    return
  }
  const items = form.value.items.filter((it: any) => it.productId)
  if (items.length === 0) {
    message.warning('请至少添加一行要货明细')
    return
  }
  if (items.some((it: any) => !it.quantity || it.quantity < 1)) {
    message.warning('要货数量必须大于 0')
    return
  }
  saving.value = true
  try {
    const payload = {
      id: formId.value,
      deptId: form.value.deptId,
      projectId: form.value.projectId,
      supplierId: form.value.supplierId,
      requireDate: form.value.requireDate,
      remark: form.value.remark,
      items: items.map((it: any) => ({
        productId: it.productId,
        quantity: Number(it.quantity),
        expectPrice: Number(it.expectPrice || 0),
        remark: it.remark
      }))
    }
    if (formId.value) {
      await updateRequisition(payload)
      message.success('要货单已更新')
    } else {
      await createRequisition(payload)
      message.success('要货单已保存为草稿')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.req-editor {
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

    &.required::before {
      content: '*';
      color: var(--danger-text);
      margin-right: 4px;
    }
  }

  .no {
    font-size: 13px;
    font-weight: 600;
    color: var(--accent-text);
    font-variant-numeric: tabular-nums;
  }

  .grow {
    flex: 1;
  }
}

.items {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
}

.items-head {
  display: flex;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-light, var(--color-palette-f2f2f7));
  font-size: 13px;
  font-weight: 600;

  .items-count {
    font-weight: 400;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.items-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;

  .sum {
    font-size: 13px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));

    b {
      margin-left: 8px;
      font-size: 16px;
      color: var(--accent-text);
      font-variant-numeric: tabular-nums;
    }
  }
}

.opt-model {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 78vh;
  overflow-y: auto;
}
</style>
