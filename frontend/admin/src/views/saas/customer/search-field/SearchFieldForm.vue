<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="form.id ? '编辑筛选条件' : '新增筛选条件'"
    width="580px"
    append-to-body
    :close-on-click-modal="false"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
      <el-form-item label="筛选维度" prop="fieldKey">
        <el-select
          v-model="form.fieldKey"
          class="w-full"
          placeholder="选择要开放的筛选维度"
          @change="handleKeyChange"
        >
          <el-option
            v-for="key in Object.keys(supportedKeys)"
            :key="key"
            :label="`${key} · ${SEARCH_FIELD_KEY_HINTS[key] || '自定义维度'}`"
            :value="key"
          />
        </el-select>
        <div class="form-hint-block">
          维度对应客户表里真实存在的数据列，不能自由填写 —— 填一个后端不认的维度，业务员筛了没有任何效果。
        </div>
      </el-form-item>

      <el-form-item label="显示名称" prop="fieldLabel">
        <el-input v-model="form.fieldLabel" maxlength="64" placeholder="客户列表筛选区显示的名字，如「意向等级」" />
      </el-form-item>

      <el-form-item label="控件类型">
        <!-- 类型由维度决定：把「客户状态」配成文本框，业务员输入「签约」永远搜不到东西，
             所以这里只展示不给改。要改类型请换一个维度。 -->
        <el-tag effect="plain" round>{{ typeLabel }}</el-tag>
        <span class="form-hint">由维度决定，不可修改</span>
      </el-form-item>

      <el-form-item v-if="isSelectType" label="下拉候选">
        <el-select
          v-model="form.options"
          multiple
          filterable
          allow-create
          default-first-option
          :reserve-keyword="false"
          class="w-full"
          placeholder="留空 = 使用系统内置选项（如客户状态的 4 档）"
        >
          <el-option v-for="o in form.options" :key="o" :label="o" :value="o" />
        </el-select>
        <div class="form-hint-block">
          回车添加一个候选。留空时使用系统内置：客户级别取 A/B/C，房屋户型与施工阶段取内置列表，渠道来源取渠道表全部启用渠道。
        </div>
      </el-form-item>

      <el-form-item label="启用">
        <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        <span class="form-hint">停用后业务员的客户列表上不再出现这个筛选框</span>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import {
  SEARCH_FIELD_KEY_HINTS,
  SEARCH_FIELD_TYPES,
  createSearchField,
  getSearchFieldSupportedKeys,
  updateSearchField,
  type CustomerSearchFieldVO
} from '@/api/saas/customer'

/**
 * 搜索字段 新增 / 编辑弹窗
 *
 * 从 index.vue 拆出来是为了把两个文件都压在 400 行以内。
 */
defineOptions({ name: 'CustomerSearchFieldForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref()

/** 维度 -> 固定类型，来自后端（不在前端抄一份白名单，抄了必然漂） */
const supportedKeys = ref<Record<string, number>>({})

const form = reactive<CustomerSearchFieldVO>({
  id: undefined,
  fieldKey: '',
  fieldLabel: '',
  fieldType: 1,
  options: [],
  enabled: 1
})

const typeLabel = computed(() => {
  const type = supportedKeys.value[form.fieldKey] || form.fieldType || 1
  return (SEARCH_FIELD_TYPES as Record<number, { label: string }>)[type]?.label || '—'
})

const isSelectType = computed(() => (supportedKeys.value[form.fieldKey] || form.fieldType) === 2)

const rules = {
  fieldKey: [{ required: true, message: '请选择筛选维度', trigger: 'change' }],
  fieldLabel: [{ required: true, message: '显示名称不能为空', trigger: 'blur' }]
}

const loadSupportedKeys = async () => {
  if (Object.keys(supportedKeys.value).length > 0) return
  supportedKeys.value = (await getSearchFieldSupportedKeys().catch(() => ({}))) || {}
}

const reset = () => {
  form.id = undefined
  form.fieldKey = ''
  form.fieldLabel = ''
  form.fieldType = 1
  form.options = []
  form.enabled = 1
  formRef.value?.clearValidate()
}

/** @param row 传 row 是编辑，不传是新增 */
const open = async (row?: CustomerSearchFieldVO) => {
  reset()
  await loadSupportedKeys()
  if (row) {
    form.id = row.id
    form.fieldKey = row.fieldKey
    form.fieldLabel = row.fieldLabel
    form.fieldType = row.fieldType
    form.options = [...(row.options || [])]
    form.enabled = row.enabled ?? 1
  }
  dialogVisible.value = true
}

/** 切到非下拉维度时清空候选：留着会让「文本维度」带着一份没人使用的数据 */
const handleKeyChange = () => {
  form.fieldType = supportedKeys.value[form.fieldKey] || 1
  if (!isSelectType.value) {
    form.options = []
  }
  // 显示名空着时给一个默认值，省掉「选完维度还要想个名字」的一步
  if (!form.fieldLabel && form.fieldKey) {
    form.fieldLabel = (SEARCH_FIELD_KEY_HINTS[form.fieldKey] || form.fieldKey).split('（')[0]
  }
}

const submitForm = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const data: CustomerSearchFieldVO = {
      id: form.id,
      fieldKey: form.fieldKey,
      fieldLabel: form.fieldLabel,
      // 类型由后端按维度固定，这里传的是「我看到的」，仅供后端做一致性校验
      fieldType: supportedKeys.value[form.fieldKey] || form.fieldType,
      options: isSelectType.value ? form.options : [],
      enabled: form.enabled
    }
    if (form.id) {
      await updateSearchField(data)
      message.success('筛选条件已更新')
    } else {
      await createSearchField(data)
      message.success('筛选条件已创建')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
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
