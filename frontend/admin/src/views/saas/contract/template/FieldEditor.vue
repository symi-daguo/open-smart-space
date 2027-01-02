<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="mode === 'create' ? '新增字段' : '编辑字段'"
    width="460px"
    append-to-body
    :close-on-click-modal="false"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
      <el-form-item label="字段标识" prop="key">
        <el-input v-model="form.key" placeholder="buyerName" :disabled="mode === 'edit'" />
        <div class="form-hint">英文开头，可带数字下划线；PDF 渲染时按它取值，保存后不可改</div>
      </el-form-item>
      <el-form-item label="显示名" prop="label">
        <el-input v-model="form.label" placeholder="比如：甲方名称" />
      </el-form-item>
      <el-form-item label="字段类型" prop="type">
        <el-radio-group v-model="form.type">
          <el-radio value="text">文本</el-radio>
          <el-radio value="date">日期</el-radio>
          <el-radio value="amount">金额</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="所在位置">
        <span class="form-hint">
          第 {{ pageNo }} 页 ·
          {{ form.rect ? `${form.rect.x.toFixed(1)}%, ${form.rect.y.toFixed(1)}% · ${form.rect.w.toFixed(1)}%×${form.rect.h.toFixed(1)}%` : '未框选' }}
        </span>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" @click="confirm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { ContractFieldType, TemplateFieldVO } from '@/api/saas/contract'
import type { PctRect } from './coord'

defineOptions({ name: 'ContractFieldEditor' })

const props = defineProps({
  /** 已有字段，用来查重（字段标识全局唯一，跨页也不能重名） */
  fields: { type: Array as () => TemplateFieldVO[], default: () => [] },
  pageNo: { type: Number, default: 1 }
})

const emit = defineEmits<{ (e: 'confirm', field: TemplateFieldVO): void }>()

interface FormState {
  key: string
  label: string
  type: ContractFieldType
  rect: PctRect | null
  editKey: string
  /** 编辑已有字段时保留它原来的页码，避免被改到当前页 */
  pageNo: number
}

const visible = ref(false)
const mode = ref<'create' | 'edit'>('create')
const formRef = ref()
const form = reactive<FormState>({
  key: '',
  label: '',
  type: 'text',
  rect: null,
  editKey: '',
  pageNo: 1
})

const rules = reactive({
  key: [
    { required: true, message: '字段标识不能为空', trigger: 'blur' },
    {
      pattern: /^[A-Za-z_][A-Za-z0-9_]{0,31}$/,
      message: '只能用字母开头的英文/数字/下划线，最长 32 位',
      trigger: 'blur'
    },
    {
      validator: (_rule: any, value: string, callback: any) => {
        const dup = props.fields.some((f) => f.key === value && f.key !== form.editKey)
        callback(dup ? new Error('字段标识已存在') : undefined)
      },
      trigger: 'blur'
    }
  ],
  label: [{ required: true, message: '显示名不能为空', trigger: 'blur' }]
})

const reset = (rect: PctRect | null) => {
  form.key = ''
  form.label = ''
  form.type = 'text'
  form.rect = rect
  form.editKey = ''
  form.pageNo = props.pageNo
  formRef.value?.clearValidate()
}

const openCreate = (rect: PctRect, suggestedKey: string) => {
  mode.value = 'create'
  reset(rect)
  form.key = suggestedKey
  visible.value = true
}

const openEdit = (field: TemplateFieldVO) => {
  mode.value = 'edit'
  reset({ x: field.x, y: field.y, w: field.width, h: field.height })
  form.key = field.key
  form.label = field.label
  form.type = field.type
  form.editKey = field.key
  form.pageNo = field.page
  visible.value = true
}

const confirm = async () => {
  const valid = await formRef.value?.validate()
  const rect = form.rect
  if (!valid || !rect) return
  emit('confirm', {
    key: form.key,
    label: form.label,
    type: form.type,
    page: form.pageNo,
    coordMode: 'percent',
    x: rect.x,
    y: rect.y,
    width: rect.w,
    height: rect.h
  })
  visible.value = false
}

defineExpose({ openCreate, openEdit })
</script>

<style lang="scss" scoped>
.form-hint {
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
