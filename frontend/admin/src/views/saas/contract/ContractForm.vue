<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="isEdit ? '编辑合同' : '新建合同'"
    width="760px"
    :close-on-click-modal="false"
    append-to-body
    @closed="onClosed"
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="92px" v-loading="loading">
      <el-row :gutter="16">
        <el-col :span="14">
          <el-form-item label="合同标题" prop="title">
            <el-input v-model="formData.title" placeholder="例如：大锅小区 3-1801 智能家居施工合同" maxlength="80" show-word-limit />
          </el-form-item>
        </el-col>
        <el-col :span="10">
          <el-form-item label="合同编号">
            <el-input :model-value="formData.contractNo || '保存后自动生成'" disabled />
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item label="合同模板" prop="templateId">
            <el-select
              v-model="formData.templateId"
              placeholder="选择模板后出现填写项"
              class="w-full"
              :disabled="isEdit"
              @change="handleTemplateChange"
            >
              <el-option v-for="t in templateList" :key="t.id" :label="t.name" :value="t.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="关联客户">
            <el-select
              v-model="formData.customerId"
              placeholder="输入姓名或手机号搜索"
              clearable
              filterable
              remote
              :remote-method="searchCustomer"
              :loading="customerLoading"
              class="w-full"
            >
              <el-option
                v-for="c in customerOptions"
                :key="c.id"
                :label="`${c.name}${c.phone ? ' · ' + c.phone : ''}`"
                :value="c.id"
              />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>

      <el-form-item label="关联项目">
        <el-select
          v-model="formData.projectId"
          placeholder="可不选"
          clearable
          filterable
          class="w-full"
        >
          <el-option v-for="p in projectOptions" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
      </el-form-item>

      <!-- 模板字段：类型只有 text / date / amount，够覆盖合同正文的填充项 -->
      <div class="section-title"><span class="bar"></span>合同内容</div>

      <el-empty
        v-if="templateFields.length === 0"
        :image-size="60"
        description="选择的模板还没有标注字段，去「合同模板」里先标注字段位置"
      />
      <el-row v-else :gutter="16">
        <el-col v-for="field in templateFields" :key="field.key" :span="field.type === 'text' ? 24 : 12">
          <el-form-item :label="field.label" :prop="`values.${field.key}`">
            <el-input
              v-if="field.type === 'text'"
              v-model="formData.values[field.key]"
              :placeholder="`请输入${field.label}`"
              maxlength="200"
            />
            <el-date-picker
              v-else-if="field.type === 'date'"
              v-model="formData.values[field.key]"
              type="date"
              value-format="YYYY-MM-DD"
              :placeholder="`选择${field.label}`"
              class="w-full"
            />
            <el-input-number
              v-else
              v-model="formData.values[field.key]"
              :precision="2"
              :controls="false"
              :min="0"
              placeholder="0.00"
              class="w-full"
            />
            <span class="field-page">第 {{ field.page }} 页</span>
          </el-form-item>
        </el-col>
      </el-row>

    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">保存草稿</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import {
  createContract,
  getTemplate,
  getTemplatePage,
  updateContract,
  type ContractTemplateVO,
  type ContractVO,
  type TemplateFieldVO
} from '@/api/saas/contract'
import { getCustomerPage } from '@/api/saas/customer'
import { getProjectPage } from '@/api/saas/project'
import { parseFields } from './shared'

defineOptions({ name: 'ContractForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const isEdit = ref(false)
const loading = ref(false)
const submitting = ref(false)
const formRef = ref()
const templateList = ref<ContractTemplateVO[]>([])
const templateFields = ref<TemplateFieldVO[]>([])
const customerOptions = ref<any[]>([])
const customerLoading = ref(false)
const projectOptions = ref<any[]>([])

interface ContractFormData extends ContractVO {
  values: Record<string, any>
}

const defaultForm = (): ContractFormData => ({
  id: undefined,
  contractNo: '',
  title: '',
  templateId: undefined,
  customerId: undefined,
  projectId: undefined,
  fieldValues: undefined,
  values: {}
})

const formData = ref<ContractFormData>(defaultForm())

const rules = reactive({
  title: [{ required: true, message: '合同标题不能为空', trigger: 'blur' }],
  templateId: [{ required: true, message: '请选择合同模板', trigger: 'change' }]
})

const searchCustomer = async (query: string) => {
  customerLoading.value = true
  try {
    const kw = (query || '').trim()
    const data = await getCustomerPage({
      pageNo: 1,
      pageSize: 20,
      ...(/^\d{6,}$/.test(kw) ? { phone: kw } : { name: kw || undefined })
    })
    customerOptions.value = data.list || []
  } finally {
    customerLoading.value = false
  }
}

const loadOptions = async () => {
  if (templateList.value.length === 0) {
    const data = await getTemplatePage({ pageNo: 1, pageSize: 100 })
    templateList.value = data.list || []
  }
  if (projectOptions.value.length === 0) {
    const data = await getProjectPage({ pageNo: 1, pageSize: 100 })
    projectOptions.value = data.list || []
  }
  await searchCustomer('')
}

/** 换模板要重建字段表单，但已填的值按 key 保留，避免手一抖全丢 */
const handleTemplateChange = async (templateId: number) => {
  if (!templateId) {
    templateFields.value = []
    return
  }
  loading.value = true
  try {
    const template = await getTemplate(templateId)
    templateFields.value = parseFields(template?.fields)
    const nextValues: Record<string, any> = {}
    templateFields.value.forEach((f) => {
      nextValues[f.key] = formData.value.values[f.key] ?? (f.type === 'amount' ? undefined : '')
    })
    formData.value.values = nextValues
  } finally {
    loading.value = false
  }
}

/** fieldValues 在库里是 jsonb，可能是对象也可能是字符串 */
const parseJsonValues = (content: unknown): Record<string, any> => {
  if (!content) return {}
  if (typeof content === 'string') {
    try {
      return JSON.parse(content)
    } catch {
      return {}
    }
  }
  return content as Record<string, any>
}

const open = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  isEdit.value = type === 'update'
  formData.value = defaultForm()
  formRef.value?.clearValidate()
  await loadOptions()
  if (type === 'update' && id) {
    loading.value = true
    try {
      const data: any = await getContract(id)
      formData.value = {
        ...defaultForm(),
        ...data,
        values: parseJsonValues(data?.fieldValues)
      }
      if (data.templateId) {
        const template = await getTemplate(data.templateId)
        templateFields.value = parseFields(template?.fields)
      }
      if (data.customerId) {
        customerOptions.value = [
          ...customerOptions.value,
          { id: data.customerId, name: data.customerName || `客户#${data.customerId}` }
        ]
      }
    } finally {
      loading.value = false
    }
  }
}

const onClosed = () => {
  formRef.value?.resetFields()
  formData.value = defaultForm()
  templateFields.value = []
}

const submitForm = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) return

  // 金额统一转成两位小数字符串，PDF 里才会是 12,800.00 这种规整样子
  const values: Record<string, any> = {}
  templateFields.value.forEach((f) => {
    const raw = formData.value.values[f.key]
    if (f.type === 'amount') {
      values[f.key] = raw === undefined || raw === null || raw === '' ? '' : Number(raw).toFixed(2)
    } else {
      values[f.key] = raw ?? ''
    }
  })

  submitting.value = true
  try {
    // 后端 SaveReqVO 的 fieldValues 是对象（jsonb 直接存），不传 JSON 字符串
    const payload: ContractVO = {
      id: formData.value.id,
      title: formData.value.title,
      templateId: formData.value.templateId,
      customerId: formData.value.customerId,
      projectId: formData.value.projectId,
      fieldValues: values
    }
    if (isEdit.value) {
      await updateContract(payload)
      message.success('合同已更新')
    } else {
      await createContract(payload)
      message.success('合同草稿已保存，可在列表里签署')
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
.section-title {
  display: flex;
  align-items: center;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin: 4px 0 16px;

  .bar {
    display: inline-block;
    width: 3px;
    height: 14px;
    margin-right: 8px;
    border-radius: 4px;
    background: linear-gradient(180deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6));
  }
}

.field-page {
  margin-left: 8px;
  font-size: 11px;
  color: var(--text-placeholder, var(--color-palette-a8a8b8));
  white-space: nowrap;
}
</style>
