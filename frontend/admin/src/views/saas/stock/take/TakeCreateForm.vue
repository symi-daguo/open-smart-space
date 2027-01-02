<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    title="新建盘点单"
    width="560px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" v-loading="loading">
      <el-form-item label="盘点仓库" prop="warehouseId">
        <el-select v-model="form.warehouseId" placeholder="请选择仓库" filterable class="w-full">
          <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id">
            <span>{{ w.name }}</span>
            <span v-if="w.isDefault" class="opt-hint">默认</span>
          </el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="产品范围" prop="productIds">
        <el-select
          v-model="form.productIds"
          multiple
          filterable
          clearable
          placeholder="留空 = 全盘（仓库里所有有账面库存的产品）"
          class="w-full"
        >
          <el-option
            v-for="p in productList"
            :key="p.id"
            :label="`${p.name}${p.model ? ' · ' + p.model : ''}`"
            :value="p.id"
          />
        </el-select>
        <div class="form-hint">
          只盘指定产品时，账面为 0 的产品也会生成明细行 —— 这类产品才可能盘出「盘盈」
        </div>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="form.remark"
          type="textarea"
          :rows="2"
          maxlength="200"
          placeholder="例如「当月月末全盘」"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="loading" @click="submit">创建并开始盘点</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import { createStockTake, getWarehouseSimpleList } from '@/api/saas/stock'

/**
 * 新建盘点单
 *
 * 只让用户选「盘哪个仓库、盘哪些产品」，明细由后端按余额快照生成：
 * 让前端把余额行捞过来再回传，等于把快照的口径交给了浏览器，
 * 两份页面同时打开时会生成两份不一样的账面数。
 */
defineOptions({ name: 'StockTakeCreateForm' })

const emit = defineEmits(['created'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const formRef = ref()
const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])

const form = ref<{ warehouseId?: number; productIds: number[]; remark: string }>({
  warehouseId: undefined,
  productIds: [],
  remark: ''
})

const rules = { warehouseId: [{ required: true, message: '请选择盘点仓库', trigger: 'change' }] }

const open = async () => {
  visible.value = true
  form.value = { warehouseId: undefined, productIds: [], remark: '' }
  formRef.value?.clearValidate()
  loading.value = true
  try {
    const [warehouses, products] = await Promise.all([
      getWarehouseSimpleList(),
      getProductSimpleList()
    ])
    warehouseList.value = warehouses || []
    productList.value = products || []
    const defaultWarehouse = warehouseList.value.find((w) => w.isDefault)
    form.value.warehouseId = defaultWarehouse?.id || warehouseList.value[0]?.id
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const submit = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  loading.value = true
  try {
    const id = await createStockTake({
      warehouseId: form.value.warehouseId as number,
      productIds: form.value.productIds.length ? form.value.productIds : undefined,
      remark: form.value.remark || undefined
    })
    message.success('盘点单已创建，开始录入实盘数量')
    visible.value = false
    emit('created', id)
  } finally {
    loading.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.opt-hint {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--success-text);
}
</style>
