<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="isEdit ? '编辑印章' : '新增印章'"
    width="560px"
    :close-on-click-modal="false"
    append-to-body
    @closed="onClosed"
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="88px" v-loading="uploading">
      <el-form-item label="印章名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：XX 科技合同专用章" maxlength="32" show-word-limit />
      </el-form-item>

      <el-form-item label="印章类型" prop="type">
        <el-radio-group v-model="formData.type">
          <el-radio v-for="(label, key) in SEAL_TYPE" :key="key" :value="Number(key)">
            {{ label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="印章图片" prop="imageUrl">
        <div class="upload-block">
          <el-upload
            class="seal-upload"
            action="#"
            accept="image/png,image/jpeg"
            :show-file-list="false"
            :http-request="handleUpload"
            :before-upload="beforeUpload"
            :disabled="uploading"
          >
            <div v-if="formData.imageUrl" class="preview-box">
              <img
                :src="formData.imageUrl"
                :style="{ opacity: (formData.opacity ?? 100) / 100 }"
                alt=""
              />
              <div class="preview-mask">
                <Icon icon="ep:refresh" :size="18" />
                <span>重新上传</span>
              </div>
            </div>
            <div v-else class="upload-empty">
              <Icon icon="ep:upload-filled" :size="22" />
              <span>点击上传 PNG</span>
            </div>
          </el-upload>

          <div class="upload-info">
            <div v-if="formData.imageUrl && formData.width && formData.height" class="dim-line">
              尺寸
              <b>{{ formData.width }} × {{ formData.height }}</b>
              px
            </div>
            <div v-else class="dim-line muted">上传后显示实际尺寸</div>
            <div v-if="sizeWarning" class="warn-line">{{ sizeWarning }}</div>
            <div class="hint-line">透明背景 PNG、正方形效果最好；低于 200px 盖章会发虚</div>
          </div>
        </div>
      </el-form-item>

      <el-form-item label="透明度">
        <div class="opacity-row">
          <el-slider v-model="formData.opacity" :min="10" :max="100" :step="5" class="opacity-slider" />
          <span class="opacity-value">{{ formData.opacity }}%</span>
        </div>
        <div class="hint-line">盖在 PDF 上时的不透明度，合同正文需要透出时调到 80% 左右</div>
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
import type { UploadRawFile, UploadRequestOptions } from 'element-plus'
import { SEAL_TYPE, uploadContractAsset, createSeal, updateSeal, type SealVO } from '@/api/saas/contract'

defineOptions({ name: 'ContractSealForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const isEdit = ref(false)
const uploading = ref(false)
const submitting = ref(false)
const formRef = ref()

const defaultForm = (): SealVO => ({
  id: undefined,
  name: '',
  type: 1,
  imageUrl: '',
  width: undefined,
  height: undefined,
  opacity: 100
})

const formData = ref<SealVO>(defaultForm())

const rules = reactive({
  name: [{ required: true, message: '印章名称不能为空', trigger: 'blur' }],
  type: [{ required: true, message: '请选择印章类型', trigger: 'change' }],
  imageUrl: [{ required: true, message: '请上传印章图片', trigger: 'change' }]
})

/**
 * 尺寸提示分三种：
 *   - 不是正方形 → 盖章框按正方形预留时会拉变形
 *   - 太小 → 放大后糊
 *   - 太大 → 文件大、没必要
 */
const sizeWarning = computed(() => {
  const { width, height } = formData.value
  if (!width || !height) return ''
  const ratio = width / height
  if (ratio < 0.8 || ratio > 1.25) return '当前图片不是正方形，盖章时可能被拉伸'
  if (Math.max(width, height) < 200) return '图片偏小，建议 200~400px'
  if (Math.max(width, height) > 1200) return '图片偏大，建议压到 400px 以内'
  return ''
})

/** 读图片原始像素：印章盖到 PDF 上的缩放比要靠它算，不能只存 url */
const measure = (url: string) =>
  new Promise<{ width: number; height: number }>((resolve) => {
    const img = new Image()
    img.onload = () => resolve({ width: img.naturalWidth, height: img.naturalHeight })
    img.onerror = () => resolve({ width: 0, height: 0 })
    img.src = url
  })

const beforeUpload = (file: UploadRawFile) => {
  const isImage = ['image/png', 'image/jpeg'].includes(file.type)
  if (!isImage) {
    message.notifyWarning('只支持 PNG / JPG 图片')
    return false
  }
  if (file.size / 1024 / 1024 > 2) {
    message.notifyWarning('印章图片不能超过 2MB')
    return false
  }
  return true
}

const handleUpload = async (options: UploadRequestOptions) => {
  uploading.value = true
  try {
    const url = await uploadContractAsset(options.file as File)
    if (!url) {
      message.error('上传失败：未拿到图片地址')
      return
    }
    const { width, height } = await measure(url)
    formData.value.imageUrl = url
    formData.value.width = width
    formData.value.height = height
    formRef.value?.validateField('imageUrl')
  } finally {
    uploading.value = false
  }
}

const open = (seal?: SealVO) => {
  dialogVisible.value = true
  isEdit.value = !!seal?.id
  formData.value = seal?.id ? { ...defaultForm(), ...seal, opacity: seal.opacity ?? 100 } : defaultForm()
  formRef.value?.clearValidate()
}

const onClosed = () => {
  formRef.value?.resetFields()
  formData.value = defaultForm()
}

const submitForm = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) return
  submitting.value = true
  try {
    const payload: SealVO = {
      id: formData.value.id,
      name: formData.value.name,
      type: formData.value.type,
      imageUrl: formData.value.imageUrl,
      width: formData.value.width,
      height: formData.value.height,
      opacity: formData.value.opacity
    }
    if (isEdit.value) {
      await updateSeal(payload)
      message.success('印章已更新')
    } else {
      await createSeal(payload)
      message.success('印章已创建')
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
.upload-block {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.seal-upload :deep(.el-upload) {
  width: 128px;
  height: 128px;
  border: 1px dashed var(--border-strong, var(--color-palette-d8d8e4));
  border-radius: 8px;
  overflow: hidden;
  transition: border-color 0.2s;

  &:hover {
    border-color: var(--brand-primary, var(--color-palette-2157ac));
  }
}

.preview-box {
  position: relative;
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: var(--color-palette-ffffff);
  /* 棋盘格：一眼看出 PNG 是否抠干净 */
  background-image: linear-gradient(45deg, var(--color-palette-f2f2f7) 25%, transparent 25%),
    linear-gradient(-45deg, var(--color-palette-f2f2f7) 25%, transparent 25%),
    linear-gradient(45deg, transparent 75%, var(--color-palette-f2f2f7) 75%),
    linear-gradient(-45deg, transparent 75%, var(--color-palette-f2f2f7) 75%);
  background-size: 16px 16px;
  background-position: 0 0, 0 8px, 8px -8px, -8px 0;

  img {
    max-width: 90%;
    max-height: 90%;
    object-fit: contain;
  }

  .preview-mask {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 4px;
    font-size: 12px;
    color: var(--color-palette-ffffff);
    background: rgb(28 27 46 / 55%);
    opacity: 0;
    transition: opacity 0.2s;
  }

  &:hover .preview-mask {
    opacity: 1;
  }
}

.upload-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  height: 100%;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.upload-info {
  flex: 1;
  min-width: 0;
  padding-top: 4px;
}

.dim-line {
  font-size: 13px;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;

  &.muted {
    color: var(--text-placeholder, var(--color-palette-a8a8b8));
  }
}

.warn-line {
  margin-top: 8px;
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
  color: var(--warning-text);
  background: var(--state-warning-bg);
}

.hint-line {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.opacity-row {
  display: flex;
  align-items: center;
  gap: 16px;
  width: 100%;
}

.opacity-slider {
  flex: 1;
}

.opacity-value {
  width: 42px;
  font-size: 13px;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}
</style>
