<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog v-model="visible" title="另存为模板" width="520px" append-to-body>
    <el-alert type="info" :closable="false" show-icon class="mb-12px">
      会把该方案的<strong>房间与产品清单</strong>复制成模板。户型图、房间轮廓、点位坐标不会带过去
      —— 模板是「配了什么」，不是「画在哪」。
    </el-alert>
    <el-form :model="form" label-width="84px">
      <el-form-item label="源方案">
        <span class="source-name">{{ form.planName || '—' }}</span>
      </el-form-item>
      <el-form-item label="模板名称" required>
        <el-input v-model="form.name" placeholder="例如：三居全屋智能标准包" maxlength="64" show-word-limit />
      </el-form-item>
      <el-form-item label="模板说明">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="200"
          placeholder="适合什么户型 / 包含哪些子系统，方便同事挑模板"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存为模板</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { createTemplate } from '@/api/saas/plan/template'

defineOptions({ name: 'SaveAsTemplateDialog' })

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const submitting = ref(false)
const form = reactive({
  planId: '',
  planName: '',
  name: '',
  description: ''
})

/** 由方案列表调用：传整行，名称默认「方案名 + 模板」省一次输入 */
const open = (plan: { id: string; name: string }) => {
  form.planId = plan.id
  form.planName = plan.name
  form.name = plan.name ? `${plan.name}（模板）` : ''
  form.description = ''
  visible.value = true
}

const handleSubmit = async () => {
  if (!form.name.trim()) {
    message.warning('请填写模板名称')
    return
  }
  submitting.value = true
  try {
    await createTemplate({
      planId: form.planId,
      name: form.name.trim(),
      description: form.description || undefined
    })
    message.success('已存为模板，可在「模板管理」里套用')
    visible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.mb-12px {
  margin-bottom: 12px;
}

.source-name {
  color: var(--text-primary, var(--color-palette-17407f));
  font-weight: 500;
}
</style>
