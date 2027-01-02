<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="formId ? '编辑备货单 · ' + form.prepNo : '新建备货单'"
    width="1040px"
    top="6vh"
    :close-on-click-modal="false"
    append-to-body
  >
    <div v-loading="loading" class="prep-editor">
      <div class="head-row">
        <div class="head-item">
          <span class="lbl">单号</span>
          <span class="no">{{ form.prepNo || '保存后生成' }}</span>
        </div>
        <div class="head-item grow">
          <span class="lbl required">备货仓库</span>
          <el-select v-model="form.warehouseId" placeholder="选择入库仓库" filterable class="!w-240px">
            <el-option v-for="w in warehouseOptions" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </div>
        <div class="head-item grow">
          <span class="lbl">备注</span>
          <el-input v-model="form.remark" placeholder="选填，例如：常用面板备一批" maxlength="512" class="grow" />
        </div>
      </div>

      <div class="tips">
        <Icon icon="ep:info-filled" class="mr-5px" />
        产品若开启了「批次管理」，入库必须填批次号，否则后端会拒绝入库；
        成本价留空时按产品当前成本价入账（填 0 会把在库加权成本摊薄）。
      </div>

      <div class="items">
        <div class="items-head">
          <span>备货明细</span>
          <span class="items-count">共 {{ form.items.length }} 行</span>
        </div>
        <el-table :data="form.items" size="small" row-key="uid" max-height="380">
          <el-table-column label="产品" min-width="220">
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
                  <span v-if="p.enableBatch" class="opt-tag">需批次</span>
                </el-option>
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="备货数量" width="110" align="center">
            <template #default="{ row }">
              <el-input-number v-model="row.prepQty" :min="1" :controls="false" size="small" class="w-full" />
            </template>
          </el-table-column>
          <el-table-column label="批次号" width="150">
            <template #default="{ row }">
              <el-input
                v-model="row.batchNo"
                size="small"
                :placeholder="row.enableBatch ? '必填' : '选填'"
                maxlength="64"
              />
            </template>
          </el-table-column>
          <el-table-column label="成本价" width="120" align="center">
            <template #default="{ row }">
              <el-input-number
                v-model="row.costPrice"
                :min="0"
                :precision="2"
                :controls="false"
                size="small"
                placeholder="按产品"
                class="w-full"
              />
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="140">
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
          <span class="sum">计划数量合计 <b>{{ qtyTotal }}</b></span>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存备货单</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import { getWarehouseSimpleList } from '@/api/saas/stock'
import { getPrep, createPrep, updatePrep } from '@/api/saas/purchase'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'SaasPurchasePrepForm' })

const emit = defineEmits(['success'])
const message = useMessage()
const userStore = useUserStore()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const formId = ref<number>()
const productOptions = ref<any[]>([])
const warehouseOptions = ref<any[]>([])
let uidSeed = 1

const emptyForm = () => ({
  id: undefined as number | undefined,
  deptId: userStore.getUser.deptId as number | undefined,
  prepNo: '',
  warehouseId: undefined as number | undefined,
  remark: '',
  items: [] as any[]
})

const form = ref<any>(emptyForm())

const qtyTotal = computed(() =>
  form.value.items.reduce((sum: number, row: any) => sum + Number(row.prepQty || 0), 0)
)

const loadOptions = async () => {
  if (productOptions.value.length === 0) {
    productOptions.value = (await getProductSimpleList({ limit: 200 })) || []
  }
  if (warehouseOptions.value.length === 0) {
    warehouseOptions.value = (await getWarehouseSimpleList()) || []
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
      const detail = await getPrep(id)
      form.value = {
        ...emptyForm(),
        id: detail.id,
        deptId: detail.deptId,
        prepNo: detail.prepNo,
        warehouseId: detail.warehouseId,
        remark: detail.remark || '',
        items: (detail.items || []).map((it: any) => ({
          uid: uidSeed++,
          productId: it.productId,
          prepQty: it.prepQty,
          batchNo: it.batchNo || '',
          costPrice: it.costPrice == null ? undefined : Number(it.costPrice),
          remark: it.remark || '',
          enableBatch: !!productOptions.value.find((p: any) => p.id === it.productId)?.enableBatch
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
  row.enableBatch = !!product?.enableBatch
  if (row.enableBatch) {
    message.warning(`「${product.name}」启用了批次管理，入库时需要填批次号`)
  }
}

const addItem = () => {
  form.value.items.push({
    uid: uidSeed++,
    productId: undefined,
    prepQty: 1,
    batchNo: '',
    costPrice: undefined,
    remark: '',
    enableBatch: false
  })
}

const removeItem = (index: number) => {
  form.value.items.splice(index, 1)
}

const submit = async () => {
  if (!form.value.warehouseId) {
    message.warning('请选择备货仓库')
    return
  }
  const items = form.value.items.filter((it: any) => it.productId)
  if (items.length === 0) {
    message.warning('请至少添加一行备货明细')
    return
  }
  if (items.some((it: any) => !it.prepQty || it.prepQty < 1)) {
    message.warning('备货数量必须大于 0')
    return
  }
  const missingBatch = items.find((it: any) => it.enableBatch && !it.batchNo)
  if (missingBatch) {
    message.warning('有开了批次管理的产品没填批次号，请补齐后再保存')
    return
  }

  saving.value = true
  try {
    const payload = {
      id: formId.value,
      deptId: form.value.deptId,
      warehouseId: form.value.warehouseId,
      remark: form.value.remark,
      items: items.map((it: any) => ({
        productId: it.productId,
        prepQty: Number(it.prepQty),
        batchNo: it.batchNo || undefined,
        costPrice: it.costPrice == null ? undefined : Number(it.costPrice),
        remark: it.remark
      }))
    }
    if (formId.value) {
      await updatePrep(payload)
      message.success('备货单已更新')
    } else {
      await createPrep(payload)
      message.success('备货单已保存为草稿')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.prep-editor {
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

.tips {
  padding: 8px 12px;
  font-size: 12px;
  color: var(--warning-text);
  background: var(--state-warning-bg);
  border: 1px solid var(--state-warning-border);
  border-radius: 8px;
  line-height: 1.6;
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

.opt-tag {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--warning-text);
}

:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 78vh;
  overflow-y: auto;
}
</style>
