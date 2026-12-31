<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="`字段标注 · ${template?.name || ''}`"
    width="min(1180px, calc(100vw - 24px))"
    top="4vh"
    :close-on-click-modal="false"
    append-to-body
    class="designer-dialog"
    @closed="onClosed"
  >
    <div v-loading="loading" class="designer">
      <div class="designer-head">
        <el-radio-group v-model="pageNo" size="small">
          <el-radio-button v-for="p in pageCount" :key="p" :value="p">
            第 {{ p }} 页
            <span class="page-count">{{ countByPage(p) }}</span>
          </el-radio-button>
        </el-radio-group>

        <div class="head-actions">
          <el-upload
            action="#"
            accept="image/png,image/jpeg"
            :show-file-list="false"
            :http-request="handleBaseImageUpload"
            :disabled="uploading"
          >
            <el-button size="small" :loading="uploading">
              <Icon icon="ep:picture" class="mr-5px" />
              {{ currentImage ? '更换本页底图' : '上传本页底图' }}
            </el-button>
          </el-upload>
          <el-button v-if="currentImage" size="small" link type="danger" @click="clearBaseImage">
            清除
          </el-button>
        </div>
      </div>

      <el-alert type="warning" :closable="false" show-icon class="designer-alert">
        <template #title>
          标注底图必须与 PDF 第 {{ pageNo }} 页版面完全一致（同一页面、同一缩放、不含额外留白）。
          坐标按底图百分比存储，后端再按比例套到 PDF；底图与 PDF 不一致会导致字段整体偏移。
        </template>
      </el-alert>

      <div class="designer-body">
        <div class="canvas-col">
          <FieldCanvas
            :image-url="currentImage"
            :fields="pageFields"
            :selected-key="selectedKey"
            :page-no="pageNo"
            @create="handleCreate"
            @select="selectedKey = $event"
            @update="handleUpdate"
            @remove="handleRemove"
          />
        </div>

        <FieldList
          :fields="pageFields"
          :total="fields.length"
          :selected-key="selectedKey"
          :page-no="pageNo"
          :hint="pdfHint"
          @select="selectedKey = $event"
          @edit="openEditor"
          @remove="handleRemove"
        />
      </div>
    </div>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存字段</el-button>
    </template>

    <FieldEditor
      ref="editorRef"
      :fields="fields"
      :page-no="pageNo"
      @confirm="handleFieldConfirm"
    />
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  getTemplate,
  updateTemplate,
  uploadContractAsset,
  type ContractTemplateVO,
  type TemplateFieldVO
} from '@/api/saas/contract'
import type { UploadRequestOptions } from 'element-plus'
import { parseBaseImages, parseFields } from '../shared'
import { A4_PORTRAIT, formatPt, pctToPdfRect, type PctRect } from './coord'
import FieldCanvas from './FieldCanvas.vue'
import FieldList from './FieldList.vue'
import FieldEditor from './FieldEditor.vue'

defineOptions({ name: 'ContractTemplateDesigner' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const loading = ref(false)
const uploading = ref(false)
const saving = ref(false)
const template = ref<ContractTemplateVO | null>(null)
const fields = ref<TemplateFieldVO[]>([])
const baseImages = ref<Record<string, string>>({})
const pageNo = ref(1)
const selectedKey = ref('')
const editorRef = ref()

const pageCount = computed(() => Math.max(Number(template.value?.pageCount) || 1, 1))
const currentImage = computed(() => baseImages.value[String(pageNo.value)] || '')
const pageFields = computed(() => fields.value.filter((f) => f.page === pageNo.value))
const selectedField = computed(() => fields.value.find((f) => f.key === selectedKey.value))

/** 选中字段的 PDF 点坐标（A4 折算），给标注的人自查偏不偏 */
const pdfHint = computed(() => {
  const f = selectedField.value
  if (!f) return ''
  const rect = pctToPdfRect(
    { x: f.x, y: f.y, w: f.width, h: f.height },
    A4_PORTRAIT.width,
    A4_PORTRAIT.height
  )
  return `按 A4（595×842pt）折算：${formatPt(rect)}；PDF 原点在左下角，Y 已翻转`
})

const countByPage = (p: number) => fields.value.filter((f) => f.page === p).length

// ============ 底图 ============
const handleBaseImageUpload = async (options: UploadRequestOptions) => {
  uploading.value = true
  try {
    const url = await uploadContractAsset(options.file as File)
    if (!url) {
      message.error('底图上传失败')
      return
    }
    baseImages.value = { ...baseImages.value, [String(pageNo.value)]: url }
    message.success(`第 ${pageNo.value} 页底图已上传`)
  } finally {
    uploading.value = false
  }
}

const clearBaseImage = () => {
  const next = { ...baseImages.value }
  delete next[String(pageNo.value)]
  baseImages.value = next
}

// ============ 字段 ============
const nextKey = () => {
  let i = fields.value.length + 1
  while (fields.value.some((f) => f.key === `field_${i}`)) i++
  return `field_${i}`
}

const handleCreate = (rect: PctRect) => {
  editorRef.value.openCreate(rect, nextKey())
}

const openEditor = (field: TemplateFieldVO) => {
  editorRef.value.openEdit(field)
}

/** 新增和编辑都收敛到「用 key 覆盖或追加」，不用区分两种分支 */
const handleFieldConfirm = (field: TemplateFieldVO) => {
  const exists = fields.value.some((f) => f.key === field.key)
  fields.value = exists
    ? fields.value.map((f) => (f.key === field.key ? { ...f, ...field } : f))
    : [...fields.value, field]
  selectedKey.value = field.key
}

const handleUpdate = (key: string, rect: PctRect) => {
  // 拖拽用的是 w/h，字段定义用 width/height，别把 w/h 混进 payload
  fields.value = fields.value.map((f) =>
    f.key === key ? { ...f, x: rect.x, y: rect.y, width: rect.w, height: rect.h } : f
  )
}

const handleRemove = (key: string) => {
  fields.value = fields.value.filter((f) => f.key !== key)
  if (selectedKey.value === key) selectedKey.value = ''
}

// ============ 打开 / 保存 ============
const open = async (id: number) => {
  dialogVisible.value = true
  loading.value = true
  fields.value = []
  baseImages.value = {}
  pageNo.value = 1
  selectedKey.value = ''
  try {
    const data = await getTemplate(id)
    template.value = data
    fields.value = parseFields(data?.fields)
    baseImages.value = parseBaseImages(data?.baseImages)
  } finally {
    loading.value = false
  }
}

const onClosed = () => {
  template.value = null
  fields.value = []
  baseImages.value = {}
  selectedKey.value = ''
}

const save = async () => {
  if (!template.value?.id) return
  if (fields.value.length === 0) {
    message.warning('还没有标注任何字段')
    return
  }
  // 有字段却没有底图的页，坐标等于没人校对过，直接拦下
  const pagesWithFields = Array.from(new Set(fields.value.map((f) => f.page)))
  const missing = pagesWithFields.filter((p) => !baseImages.value[String(p)])
  if (missing.length > 0) {
    message.warning(`第 ${missing.join('、')} 页有字段但缺少标注底图，请先上传底图`)
    return
  }
  saving.value = true
  try {
    await updateTemplate({
      id: template.value.id,
      name: template.value.name,
      templateNo: template.value.templateNo,
      pdfUrl: template.value.pdfUrl,
      pageCount: pageCount.value,
      description: template.value.description,
      // 后端 VO 的 fields 是数组、baseImages 是对象，这里不能再 stringify
      baseImages: baseImages.value,
      fields: fields.value
    })
    message.success(`已保存 ${fields.value.length} 个字段定义`)
    dialogVisible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.designer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.page-count {
  margin-left: 4px;
  padding: 0 8px;
  border-radius: 8px;
  font-size: 11px;
  background: rgb(0 0 0 / 6%);
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.designer-alert {
  margin-bottom: 12px;

  :deep(.el-alert__title) {
    font-size: 12px;
    line-height: 1.6;
  }
}

.designer-body {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.canvas-col {
  flex: 1;
  min-width: 0;
  max-height: 62vh;
  overflow: auto;
  padding-right: 4px;
}
</style>
