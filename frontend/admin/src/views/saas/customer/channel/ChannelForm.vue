<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="form.id ? '编辑渠道' : '新增渠道'"
    width="460px"
    append-to-body
    :close-on-click-modal="false"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="渠道名称" prop="name">
        <el-input v-model="form.name" maxlength="64" placeholder="如：小区地推、老客转介绍" />
      </el-form-item>

      <el-form-item label="渠道编码" prop="code">
        <el-input v-model="form.code" maxlength="64" placeholder="投放平台回传的标识，可留空" />
        <div class="form-hint-block">
          有值时租户内唯一。投放落地页按编码回传线索，编码重复会把两个渠道的客户算到一起。
        </div>
      </el-form-item>

      <el-form-item label="启用">
        <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        <span class="form-hint">停用后新建客户时不可选，历史统计不变</span>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import {
  createCustomerChannel,
  updateCustomerChannel,
  type CustomerChannelVO
} from '@/api/saas/customer'

defineOptions({ name: 'CustomerChannelForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref()

const form = reactive<CustomerChannelVO>({
  id: undefined,
  name: '',
  code: '',
  enabled: 1
})

const rules = {
  name: [{ required: true, message: '渠道名称不能为空', trigger: 'blur' }]
}

const reset = () => {
  form.id = undefined
  form.name = ''
  form.code = ''
  form.enabled = 1
  formRef.value?.clearValidate()
}

const open = (row?: CustomerChannelVO) => {
  reset()
  if (row) {
    form.id = row.id
    form.name = row.name
    form.code = row.code || ''
    form.enabled = row.enabled ?? 1
  }
  dialogVisible.value = true
}
defineExpose({ open })

const submitForm = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const data: CustomerChannelVO = {
      id: form.id,
      name: form.name,
      code: form.code || undefined,
      enabled: form.enabled
    }
    if (form.id) {
      await updateCustomerChannel(data)
      message.success('渠道已更新')
    } else {
      await createCustomerChannel(data)
      message.success('渠道已创建')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-hint-block {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.form-hint {
  margin-left: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
