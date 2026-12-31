<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    :model-value="visible"
    :title="`标记流失 · ${customerName || ''}`"
    width="420px"
    :close-on-click-modal="false"
    append-to-body
    @update:model-value="emit('update:visible', $event)"
  >
    <el-form ref="formRef" :model="form" label-position="top">
      <el-form-item label="丢单原因" required>
        <el-select v-model="form.lostReason" placeholder="请选择丢单原因" class="!w-full">
          <el-option
            v-for="(v, k) in LOST_REASON"
            :key="k"
            :label="v.label"
            :value="k"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="补充说明（可选）">
        <el-input
          v-model="form.lostNote"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="补充说明丢单细节、后续是否还能跟进等"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="danger" :loading="submitting" @click="handleSubmit">确定标记流失</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { LOST_REASON, loseCustomer } from '@/api/saas/customer'

defineOptions({ name: 'LoseCustomerDialog' })

const props = defineProps<{
  visible: boolean
  customerId?: number
  customerName?: string
}>()

const emit = defineEmits<{
  'update:visible': [visible: boolean]
  refresh: []
}>()

const message = useMessage()
const formRef = ref()
const submitting = ref(false)
const form = ref({ lostReason: '', lostNote: '' })

const resetForm = () => {
  form.value = { lostReason: '', lostNote: '' }
  formRef.value?.clearValidate()
}

const handleSubmit = async () => {
  if (!props.customerId) return
  if (!form.value.lostReason) {
    message.warning('请选择丢单原因')
    return
  }
  submitting.value = true
  try {
    await loseCustomer({
      id: props.customerId,
      lostReason: form.value.lostReason,
      lostNote: form.value.lostNote?.trim()
    })
    message.success('已标记为流失')
    emit('update:visible', false)
    emit('refresh')
  } finally {
    submitting.value = false
  }
}

watch(
  () => props.visible,
  (open) => {
    if (open) resetForm()
  }
)
</script>
