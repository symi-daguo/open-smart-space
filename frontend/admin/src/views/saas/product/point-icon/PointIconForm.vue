<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="formType === 'create' ? '新增点位图标' : '编辑点位图标'"
    width="620px"
    :close-on-click-modal="false"
    append-to-body
    @closed="reset"
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="92px" v-loading="loading">
      <el-form-item label="图标名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：吸顶灯" maxlength="64" />
      </el-form-item>

      <el-form-item label="英文标识" prop="iconKey">
        <el-input v-model="formData.iconKey" placeholder="light-ceiling" maxlength="64">
          <template #prepend>key</template>
        </el-input>
        <div class="field-tip">
          设计器的点位靠这个标识认图标（对应 plan_item.icon_key）。只能用
          <b>小写字母 / 数字 / 短横线</b>，租户内不可重复；被方案引用后不建议再改。
        </div>
      </el-form-item>

      <el-form-item label="点位类型" prop="pointType">
        <el-select v-model="formData.pointType" class="w-full" placeholder="请选择">
          <el-option v-for="t in POINT_TYPE_OPTIONS" :key="t.value" :label="t.label" :value="t.value" />
        </el-select>
      </el-form-item>

      <el-form-item label="图标图片">
        <div class="upload-box">
          <div v-if="previewUrl" class="upload-preview">
            <img :src="previewUrl" alt="" />
            <el-button link type="danger" @click="clearImage">移除</el-button>
          </div>
          <el-upload
            v-else
            :show-file-list="false"
            accept="image/png,image/jpeg,image/svg+xml,image/webp"
            :http-request="httpRequest"
            :before-upload="beforeUpload"
            :disabled="uploading"
          >
            <el-button :loading="uploading">
              <Icon icon="ep:upload" class="mr-5px" /> 上传图片
            </el-button>
          </el-upload>
          <div class="field-tip">
            建议 <b>64 × 64</b> 的透明 PNG 或 SVG，单文件 ≤ 512KB。
            点位在户型图上只有 22px，太大的图只会拖慢设计器首屏。
          </div>
        </div>
      </el-form-item>

      <el-form-item label="SVG 源码">
        <el-input
          v-model="formData.svgContent"
          type="textarea"
          :rows="3"
          placeholder="可选：没有图片时可直接粘贴 <svg>…</svg>，矢量图缩放不糊"
        />
      </el-form-item>

      <el-form-item label="排序">
        <el-input-number v-model="formData.sort" :min="0" :max="9999" :controls="false" />
        <span class="field-tip inline">小的排在前面（同一类型内比较）</span>
      </el-form-item>

      <el-form-item label="启用">
        <el-switch v-model="formData.enabled" />
        <span class="field-tip inline">停用后不再出现在新建选择里，历史方案照旧显示</span>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { UploadRequestOptions } from 'element-plus'
import {
  POINT_TYPE_OPTIONS,
  createPointIcon,
  updatePointIcon,
  uploadPointIconImage,
  type PointIconVO
} from '@/api/saas/product/pointIcon'

defineOptions({ name: 'PointIconForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const submitting = ref(false)
const uploading = ref(false)
const formType = ref('create')
const formRef = ref()

const emptyForm = (): PointIconVO => ({
  id: undefined,
  name: '',
  iconKey: '',
  imageUrl: '',
  svgContent: '',
  pointType: 8,
  sort: 0,
  enabled: true
})

const formData = reactive<PointIconVO>(emptyForm())

/** 预览优先用图片，没有图片时用 SVG 源码 */
const previewUrl = computed(() => {
  if (formData.imageUrl) return formData.imageUrl
  if (formData.svgContent && formData.svgContent.trim().startsWith('<svg')) {
    return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(formData.svgContent)
  }
  return ''
})

const rules = {
  name: [{ required: true, message: '图标名称不能为空', trigger: 'blur' }],
  iconKey: [
    { required: true, message: '标识不能为空', trigger: 'blur' },
    {
      pattern: /^[a-z0-9][a-z0-9-]{1,63}$/,
      message: '只能用小写字母、数字和短横线（如 light-ceiling），长度 2~64',
      trigger: 'blur'
    }
  ],
  pointType: [{ required: true, message: '请选择点位类型', trigger: 'change' }]
}

const open = (row?: PointIconVO) => {
  Object.assign(formData, emptyForm())
  if (row) {
    formType.value = 'update'
    // 只挑表单真正要写的字段：把整行 Object.assign 进去会把 pointTypeName /
    // createTime 这些只读字段一起 POST 回来，后端 VO 里没有它们
    Object.assign(formData, {
      id: row.id,
      name: row.name,
      iconKey: row.iconKey,
      imageUrl: row.imageUrl || '',
      svgContent: row.svgContent || '',
      pointType: row.pointType ?? 8,
      sort: row.sort ?? 0,
      enabled: row.enabled !== false
    })
  } else {
    formType.value = 'create'
  }
  visible.value = true
}

const reset = () => {
  formRef.value?.resetFields()
  Object.assign(formData, emptyForm())
}

/** 前端先挡一次，后端还会再校验（上传接口有同样的限制） */
const beforeUpload = (file: File) => {
  if (!file.type.startsWith('image/')) {
    message.warning('只能上传图片（PNG / JPG / SVG / WEBP）')
    return false
  }
  if (file.size / 1024 > 512) {
    message.warning('图片不能超过 512KB')
    return false
  }
  return true
}

/**
 * 自定义上传：走图标库自己的 upload-image 接口
 *
 * 不用 /infra/file/upload 直传的原因：图标有额外的尺寸与体积约束，
 * 约束放在后端一处，前端换个人写也不会绕过。
 */
const httpRequest = async (options: UploadRequestOptions) => {
  uploading.value = true
  try {
    const res: any = await uploadPointIconImage(options.file as File)
    const url = res?.data
    if (!url) {
      message.error('上传成功但没拿到地址，请重试')
      return
    }
    formData.imageUrl = url
  } finally {
    uploading.value = false
  }
}

const clearImage = () => {
  formData.imageUrl = ''
}

const submit = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) return
  submitting.value = true
  try {
    if (formType.value === 'create') {
      await createPointIcon({ ...formData })
    } else {
      await updatePointIcon({ ...formData })
    }
    message.success(formType.value === 'create' ? '图标已创建' : '图标已更新')
    visible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.field-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));

  &.inline {
    width: auto;
    margin: 0 0 0 12px;
  }

  b {
    color: var(--el-text-color-regular, var(--color-palette-606266));
  }
}

.upload-box {
  width: 100%;
}

.upload-preview {
  display: flex;
  align-items: center;
  gap: 12px;

  img {
    width: 56px;
    height: 56px;
    object-fit: contain;
    padding: 4px;
    border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
    border-radius: 8px;
  }
}
</style>
