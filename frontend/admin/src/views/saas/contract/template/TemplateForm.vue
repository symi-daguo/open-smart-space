<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="isEdit ? '编辑合同模板' : '新增合同模板'"
    width="640px"
    :close-on-click-modal="false"
    append-to-body
    @closed="onClosed"
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="92px" v-loading="uploading">
      <el-form-item label="模板名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：智能家居施工合同（标准版）" maxlength="64" show-word-limit />
      </el-form-item>

      <el-form-item label="模板 PDF" prop="pdfUrl">
        <div class="pdf-block">
          <el-upload
            action="#"
            accept="application/pdf"
            :show-file-list="false"
            :http-request="handleUpload"
            :before-upload="beforeUpload"
            :disabled="uploading"
          >
            <el-button :loading="uploading">
              <Icon icon="ep:upload" class="mr-5px" />
              {{ formData.pdfUrl ? '重新上传 PDF' : '上传 PDF' }}
            </el-button>
          </el-upload>

          <div v-if="formData.pdfUrl" class="pdf-info">
            <Icon icon="ep:document" class="pdf-icon" />
            <div class="pdf-text">
              <div class="pdf-name" :title="pdfName">{{ pdfName || '已上传的模板 PDF' }}</div>
              <div class="pdf-meta">
                共 <b>{{ formData.pageCount || 1 }}</b> 页
                <el-button link type="primary" @click="previewPdf">在线预览</el-button>
              </div>
            </div>
          </div>
          <div v-else class="pdf-empty">上传后后端会解析页数，字段标注按页进行</div>
        </div>
      </el-form-item>

      <el-form-item label="说明">
        <el-input
          v-model="formData.description"
          type="textarea"
          :rows="2"
          placeholder="适用场景、版本说明"
          maxlength="500"
          show-word-limit
        />
      </el-form-item>

      <el-alert
        v-if="isEdit"
        type="info"
        :closable="false"
        show-icon
        title="修改 PDF 后，已标注字段的坐标可能失效，建议重新标注"
      />
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">
        {{ isEdit ? '保存' : '保存并去标注' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { UploadRawFile, UploadRequestOptions } from 'element-plus'
import {
  createTemplate,
  updateTemplate,
  uploadTemplatePdf,
  type ContractTemplateVO
} from '@/api/saas/contract'

defineOptions({ name: 'ContractTemplateForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const isEdit = ref(false)
const uploading = ref(false)
const submitting = ref(false)
const pdfName = ref('')
const formRef = ref()

const defaultForm = (): ContractTemplateVO => ({
  id: undefined,
  name: '',
  pdfUrl: '',
  pageCount: 1,
  description: ''
})

const formData = ref<ContractTemplateVO>(defaultForm())

const rules = reactive({
  name: [{ required: true, message: '模板名称不能为空', trigger: 'blur' }],
  pdfUrl: [{ required: true, message: '请上传模板 PDF', trigger: 'change' }]
})

const beforeUpload = (file: UploadRawFile) => {
  if (file.type !== 'application/pdf') {
    message.notifyWarning('只能上传 PDF 文件')
    return false
  }
  if (file.size / 1024 / 1024 > 20) {
    message.notifyWarning('PDF 不能超过 20MB')
    return false
  }
  return true
}

const handleUpload = async (options: UploadRequestOptions) => {
  uploading.value = true
  try {
    const { url, pageCount } = await uploadTemplatePdf(options.file as File)
    if (!url) {
      message.error('上传失败：后端未返回 PDF 地址')
      return
    }
    formData.value.pdfUrl = url
    formData.value.pageCount = pageCount || 1
    pdfName.value = (options.file as File).name
    formRef.value?.validateField('pdfUrl')
    message.success(`上传成功，共 ${pageCount || 1} 页`)
  } finally {
    uploading.value = false
  }
}

const previewPdf = () => {
  if (formData.value.pdfUrl) window.open(formData.value.pdfUrl, '_blank')
}

const open = (template?: ContractTemplateVO) => {
  dialogVisible.value = true
  isEdit.value = !!template?.id
  formData.value = template?.id ? { ...defaultForm(), ...template } : defaultForm()
  pdfName.value = ''
  formRef.value?.clearValidate()
}

const onClosed = () => {
  formRef.value?.resetFields()
  formData.value = defaultForm()
  pdfName.value = ''
}

const submitForm = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) return
  submitting.value = true
  try {
    const payload: ContractTemplateVO = {
      id: formData.value.id,
      name: formData.value.name,
      pdfUrl: formData.value.pdfUrl,
      pageCount: formData.value.pageCount,
      description: formData.value.description
    }
    if (isEdit.value) {
      await updateTemplate(payload)
      message.success('模板已更新')
      dialogVisible.value = false
      emit('success', { id: payload.id, isCreate: false })
      return
    }
    const created: any = await createTemplate(payload)
    message.success('模板已创建，接着标注字段位置')
    dialogVisible.value = false
    // 后端 create 返回的是新增 id（数字）；兼容返回整个对象的写法
    emit('success', { id: typeof created === 'number' ? created : created?.id, isCreate: true })
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.pdf-block {
  width: 100%;
}

.pdf-info {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding: 8px 12px;
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
  background: var(--surface-subtle, var(--color-palette-f7f7fa));
}

.pdf-icon {
  color: var(--color-palette-e5484d);
  font-size: 22px;
}

.pdf-text {
  min-width: 0;
  flex: 1;
}

.pdf-name {
  font-size: 13px;
  color: var(--text-primary, var(--color-palette-17407f));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pdf-meta {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.pdf-empty {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
