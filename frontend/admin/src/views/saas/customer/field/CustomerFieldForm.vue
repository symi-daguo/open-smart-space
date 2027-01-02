<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="form.id ? '编辑字段' : '新增字段'"
    width="600px"
    append-to-body
    :close-on-click-modal="false"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
      <el-form-item label="字段名称" prop="fieldName">
        <el-input v-model="form.fieldName" maxlength="64" placeholder="客户表单里显示的名字，如「房屋面积」" />
      </el-form-item>

      <el-form-item label="字段编码" prop="fieldKey">
        <el-input v-model="form.fieldKey" maxlength="64" placeholder="小写字母开头，如 house_area" />
        <div class="form-hint-block">
          编码是数据键。改编码时后端会连带迁移已填写的值，但导出脚本 / 外部对接里写死的旧编码会失效。
        </div>
      </el-form-item>

      <el-form-item label="字段类型" prop="fieldType">
        <el-select v-model="form.fieldType" class="w-full" @change="handleTypeChange">
          <el-option v-for="(v, k) in CUSTOMER_FIELD_TYPES" :key="k" :label="v.label" :value="k" />
        </el-select>
      </el-form-item>

      <!-- 选项只在单选/多选时出现：其它类型即使留着选项也用不上，藏起来比灰掉更清楚 -->
      <el-form-item v-if="isOptionType" label="选项" prop="options">
        <el-select
          v-model="form.options"
          multiple
          filterable
          allow-create
          default-first-option
          :reserve-keyword="false"
          class="w-full"
          placeholder="输入选项内容后回车，至少 2 个"
        >
          <el-option v-for="o in form.options" :key="o" :label="o" :value="o" />
        </el-select>
        <div class="form-hint-block">回车添加一个选项；选项就是客户表单里下拉能选的内容。</div>
      </el-form-item>

      <el-form-item label="是否必填">
        <el-switch v-model="form.required" />
        <span class="form-hint">必填会在客户保存时被后端再拦一次，不只靠前端红星</span>
      </el-form-item>

      <el-form-item label="PC 端显示">
        <el-switch v-model="form.visibleWeb" />
      </el-form-item>

      <el-form-item label="小程序端显示">
        <el-switch v-model="form.visibleMp" />
      </el-form-item>

      <el-form-item label="状态">
        <el-radio-group v-model="form.status">
          <el-radio :value="0">启用</el-radio>
          <el-radio :value="1">停用</el-radio>
        </el-radio-group>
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
  CUSTOMER_FIELD_TYPES,
  createCustomerField,
  updateCustomerField,
  type CustomerFieldDefVO
} from '@/api/saas/customer'

/**
 * 客户字段定义 新增 / 编辑弹窗
 *
 * 从 index.vue 拆出来是为了把两个文件都压在 400 行以内（本页 190 行 / 列表页 250 行）。
 */
defineOptions({ name: 'CustomerFieldForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref()
const isOptionType = computed(() => form.fieldType === 'select' || form.fieldType === 'multiselect')

const form = reactive<CustomerFieldDefVO>({
  id: undefined,
  fieldKey: '',
  fieldName: '',
  fieldType: 'text',
  options: [],
  required: false,
  visibleWeb: true,
  visibleMp: true,
  sort: undefined,
  status: 0
})

const rules = {
  fieldName: [{ required: true, message: '字段名称不能为空', trigger: 'blur' }],
  fieldKey: [
    { required: true, message: '字段编码不能为空', trigger: 'blur' },
    {
      pattern: /^[a-z][a-z0-9_]{1,63}$/,
      message: '小写字母开头，只能含小写字母、数字、下划线',
      trigger: 'blur'
    }
  ],
  fieldType: [{ required: true, message: '请选择字段类型', trigger: 'change' }]
}

const reset = () => {
  form.id = undefined
  form.fieldKey = ''
  form.fieldName = ''
  form.fieldType = 'text'
  form.options = []
  form.required = false
  form.visibleWeb = true
  form.visibleMp = true
  form.sort = undefined
  form.status = 0
  formRef.value?.clearValidate()
}

/**
 * 打开弹窗
 *
 * @param row 传 row 是编辑，不传是新增
 */
const open = (row?: CustomerFieldDefVO) => {
  reset()
  if (row) {
    form.id = row.id
    form.fieldKey = row.fieldKey
    form.fieldName = row.fieldName
    form.fieldType = row.fieldType
    form.options = [...(row.options || [])]
    form.required = !!row.required
    form.visibleWeb = row.visibleWeb !== false
    form.visibleMp = row.visibleMp !== false
    form.sort = row.sort
    form.status = row.status ?? 0
  }
  dialogVisible.value = true
}
defineExpose({ open })

/** 从单选切到文本时清空选项：留着会让「文本字段」带着一份没人用的选项数据 */
const handleTypeChange = () => {
  if (!isOptionType.value) {
    form.options = []
  }
}

const submitForm = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (isOptionType.value && (form.options || []).length < 2) {
    message.warning('单选/多选至少要 2 个选项')
    return
  }
  submitting.value = true
  try {
    const data: CustomerFieldDefVO = {
      id: form.id,
      fieldKey: form.fieldKey,
      fieldName: form.fieldName,
      fieldType: form.fieldType,
      options: isOptionType.value ? form.options : [],
      required: form.required,
      visibleWeb: form.visibleWeb,
      visibleMp: form.visibleMp,
      sort: form.sort,
      status: form.status
    }
    if (form.id) {
      await updateCustomerField(data)
      message.success('字段已更新')
    } else {
      await createCustomerField(data)
      message.success('字段已创建')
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
