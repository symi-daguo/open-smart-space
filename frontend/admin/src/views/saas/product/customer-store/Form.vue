<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formType === 'create' ? '添加客户产品' : '编辑客户产品'"
    width="520px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="96px" v-loading="formLoading">
      <el-form-item v-if="formType === 'create'" label="产品" prop="productId">
        <el-select
          v-model="formData.productId"
          placeholder="搜索产品名称 / 型号"
          filterable
          remote
          :remote-method="searchProduct"
          :loading="productLoading"
          class="w-full"
        >
          <el-option
            v-for="p in productOptions"
            :key="p.id"
            :label="p.name + (p.model ? '（' + p.model + '）' : '')"
            :value="p.id"
          />
        </el-select>
        <div class="form-hint">
          可添加本租户私有产品，也可添加公司产品库里的公开产品
        </div>
      </el-form-item>
      <el-form-item v-else label="产品">
        <span class="cell-main">{{ formData.productName }}</span>
      </el-form-item>
      <el-form-item label="专属价" prop="price">
        <el-input-number
          v-model="formData.price"
          :min="0"
          :precision="2"
          :controls="false"
          placeholder="留空表示按等级取价"
          class="!w-180px"
        />
        <div class="form-hint">留空 = 按客户等级价自动取；填了就是这条产品的最终价</div>
      </el-form-item>
      <el-form-item label="推荐">
        <el-switch v-model="formData.recommended" />
        <span class="form-hint inline">客户产品库里会置顶并打「推荐」标记</span>
      </el-form-item>
      <el-form-item label="排序" prop="sort">
        <el-input-number
          v-model="formData.sort"
          :min="0"
          :precision="0"
          :controls="false"
          class="!w-120px"
        />
        <span class="form-hint inline">越小越靠前</span>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="2" maxlength="255" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, unref } from 'vue'
import {
  createCustomerProduct,
  updateCustomerProduct,
  getProductSimpleList,
  type CustomerProductVO
} from '@/api/saas/product'

defineOptions({ name: 'SaasProductCustomerStoreForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const formRef = ref()
const formData = ref<any>({})
const productLoading = ref(false)
const productOptions = ref<any[]>([])

const rules = {
  productId: [{ required: true, message: '请选择产品', trigger: 'change' }]
}

const emptyForm = (customerId?: string) => ({
  id: undefined,
  customerId,
  productId: undefined,
  productName: '',
  price: undefined,
  recommended: false,
  sort: 0,
  remark: ''
})

const searchProduct = async (keyword: string) => {
  productLoading.value = true
  try {
    // 选品接口有硬上限：不带关键字会一次拉回上千条，首屏就卡
    productOptions.value = (await getProductSimpleList({ keyword, limit: 50 })) || []
  } finally {
    productLoading.value = false
  }
}

const open = (type: string, row: CustomerProductVO | undefined, customerId?: string) => {
  dialogVisible.value = true
  formType.value = type
  formData.value =
    type === 'update' && row
      ? {
          id: row.id,
          customerId: row.customerId,
          productId: row.productId,
          productName: row.productName,
          price: row.price,
          recommended: !!row.recommended,
          sort: row.sort ?? 0,
          remark: row.remark || ''
        }
      : emptyForm(customerId)
  if (type === 'create') {
    searchProduct('')
  }
  formRef.value?.clearValidate()
}
defineExpose({ open })

const submitForm = async () => {
  const elForm = unref(formRef)
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      await createCustomerProduct(formData.value)
      message.success('已加入该客户的产品清单')
    } else {
      await updateCustomerProduct(formData.value)
      message.success('已更新')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  &.inline {
    margin: 0 0 0 12px;
  }
}
</style>
