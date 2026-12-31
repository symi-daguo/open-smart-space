<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formData.id ? '编辑供应商' : '新建供应商'"
    width="720px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="96px" v-loading="formLoading">
      <el-row :gutter="20">
        <el-col :span="24">
          <el-form-item label="公司名称" prop="name">
            <el-input v-model="formData.name" placeholder="供应商公司全称，同租户内不可重名" maxlength="128" show-word-limit />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="公司地址" prop="address">
            <el-input v-model="formData.address" placeholder="选填" maxlength="256" />
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item label="联系人" prop="contactName">
            <el-input v-model="formData.contactName" placeholder="选填" maxlength="64" />
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item label="联系电话" prop="contactPhone">
            <el-input v-model="formData.contactPhone" placeholder="选填" maxlength="32" />
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item label="税号" prop="taxNo">
            <el-input v-model="formData.taxNo" placeholder="开票用，选填" maxlength="64" />
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item label="开户账号" prop="bankAccount">
            <el-input v-model="formData.bankAccount" placeholder="打款用，选填" maxlength="64" />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="状态" prop="status">
            <!-- 编辑时的状态只在新建时生效，之后统一走列表页的「停用/启用」，避免两个入口互相覆盖 -->
            <el-select v-model="formData.status" class="!w-full" :disabled="!!formData.id">
              <el-option v-for="(v, k) in SUPPLIER_STATUS" :key="k" :label="v.label" :value="Number(k)" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="备注" prop="remark">
            <el-input
              v-model="formData.remark"
              type="textarea"
              :rows="2"
              maxlength="512"
              show-word-limit
              placeholder="账期、主供品类等"
            />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { SUPPLIER_STATUS, getSupplier, createSupplier, updateSupplier } from '@/api/saas/purchase'

defineOptions({ name: 'SaasPurchaseSupplierForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref()

const emptyForm = () => ({
  id: undefined as number | undefined,
  name: '',
  address: '',
  contactName: '',
  contactPhone: '',
  bankAccount: '',
  taxNo: '',
  remark: '',
  status: 0
})

const formData = ref<any>(emptyForm())

const rules = reactive({
  name: [{ required: true, message: '供应商名称不能为空', trigger: 'blur' }]
})

const open = async (id?: number) => {
  dialogVisible.value = true
  formLoading.value = false
  formData.value = emptyForm()
  formRef.value?.clearValidate()
  if (id) {
    formLoading.value = true
    try {
      const d = await getSupplier(id)
      formData.value = { ...emptyForm(), ...d }
    } finally {
      formLoading.value = false
    }
  }
}
defineExpose({ open })

const submitForm = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate()
  if (!valid) return
  formLoading.value = true
  try {
    const data = { ...formData.value }
    if (data.id) {
      await updateSupplier(data)
      message.success('供应商已更新')
    } else {
      delete data.id
      await createSupplier(data)
      message.success('供应商已创建')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>
