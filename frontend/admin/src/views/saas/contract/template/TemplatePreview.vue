<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="template?.name || '模板预览'"
    width="min(1120px, calc(100vw - 24px))"
    top="4vh"
    :close-on-click-modal="false"
    append-to-body
    class="tpl-preview-dialog"
    @closed="handleClosed"
  >
    <!-- 顶部信息条：一眼看清这份模板标了几个字段、几页 -->
    <div class="meta-bar">
      <span class="meta-item">编号 <b>{{ template?.templateNo || '—' }}</b></span>
      <span class="meta-item">页数 <b>{{ template?.pageCount || 1 }}</b></span>
      <span class="meta-item">
        字段
        <b :class="{ 'warn-text': fields.length === 0 }">{{ fields.length }}</b>
      </span>
      <span class="meta-item">
        状态
        <el-tag :type="template?.enabled === 0 ? 'info' : 'success'" size="small" effect="light">
          {{ template?.enabled === 0 ? '已停用' : '启用中' }}
        </el-tag>
      </span>
      <span v-if="template?.description" class="meta-desc">{{ template.description }}</span>
    </div>

    <div class="preview-body">
      <!-- 左：PDF 原件 -->
      <div v-loading="pdfLoading" class="pdf-pane">
        <iframe v-if="pdfUrl" :src="pdfUrl" class="pdf-frame" title="模板 PDF" />
        <el-empty v-else-if="!pdfLoading" :image-size="90" description="这份模板还没有上传 PDF" />
      </div>

      <!-- 右：字段清单 -->
      <div class="field-pane">
        <div class="field-pane__head">
          <span>签署字段</span>
          <el-tooltip content="字段位置在「字段标注」里调整" placement="top">
            <el-icon class="tip-icon"><QuestionFilled /></el-icon>
          </el-tooltip>
        </div>

        <el-empty v-if="fields.length === 0" :image-size="70" description="还没有标注字段" />

        <div v-else class="field-list">
          <div v-for="(f, i) in fields" :key="f.key" class="field-item">
            <div class="field-item__top">
              <span class="field-index">{{ i + 1 }}</span>
              <span class="field-label">{{ f.label }}</span>
              <el-tag size="small" effect="plain" :type="typeTag(f.type)">
                {{ typeLabel(f.type) }}
              </el-tag>
            </div>
            <div class="field-item__sub">
              <code>{{ f.key }}</code>
              <span class="field-page">第 {{ f.page }} 页</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="template?.pdfUrl" :loading="downloading" @click="handleDownload">
        <Icon icon="ep:download" class="mr-5px" /> 下载原件
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { QuestionFilled } from '@element-plus/icons-vue'
import {
  downloadTemplatePdf,
  type ContractTemplateVO,
  type ContractFieldType
} from '@/api/saas/contract'
import { parseFields, safeFileName, saveBlob } from '../shared'

defineOptions({ name: 'SaasContractTemplatePreview' })

const visible = ref(false)
const template = ref<ContractTemplateVO | null>(null)
const pdfUrl = ref('')
const pdfLoading = ref(false)
const downloading = ref(false)

const fields = computed(() => parseFields(template.value?.fields))

// 后端 ContractFieldDef 的注释写的是 text/date/amount，但存量数据里有 number，
// 漏映射就会在界面上直接显示英文字段类型（实测看到「number」标签）
const TYPE_LABEL: Record<string, string> = {
  text: '文本',
  date: '日期',
  amount: '金额',
  number: '数值'
}
const typeLabel = (t: ContractFieldType | string) => TYPE_LABEL[t] || String(t)
const typeTag = (t: ContractFieldType | string) =>
  t === 'amount' || t === 'number' ? 'warning' : t === 'date' ? 'success' : 'info'

/** 打开预览：先拿 blob 再塞 iframe，避免 pdfUrl 写死绝对地址 / 直接导航丢 Authorization */
const open = async (row: ContractTemplateVO) => {
  template.value = row
  visible.value = true
  pdfUrl.value = ''
  if (!row.pdfUrl) return
  pdfLoading.value = true
  try {
    const blob = await downloadTemplatePdf(row.id as number)
    if (blob && blob.size > 0) {
      pdfUrl.value = URL.createObjectURL(blob)
    } else {
      ElMessage.warning('模板 PDF 读取为空，可能文件已被清理')
    }
  } catch {
    ElMessage.error('模板 PDF 读取失败，检查文件是否还在存储里')
  } finally {
    pdfLoading.value = false
  }
}

const handleDownload = async () => {
  if (!template.value?.id) return
  downloading.value = true
  try {
    const blob = await downloadTemplatePdf(template.value.id)
    saveBlob(blob, safeFileName(template.value.name || 'template') + '.pdf')
  } finally {
    downloading.value = false
  }
}

/** 关掉弹窗要把 objectURL 释放掉，否则每看一次就泄漏一份 PDF 内存 */
const handleClosed = () => {
  if (pdfUrl.value) {
    URL.revokeObjectURL(pdfUrl.value)
    pdfUrl.value = ''
  }
  template.value = null
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.meta-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 18px;
  padding: 10px 14px;
  margin-bottom: 12px;
  background: var(--el-fill-color-lighter, var(--color-palette-f7f7fa));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  font-size: 13px;
}

.meta-item {
  color: var(--el-text-color-regular, var(--color-palette-606266));

  b {
    color: var(--el-text-color-primary, var(--color-palette-303133));
    font-variant-numeric: tabular-nums;
  }
}

.meta-desc {
  color: var(--el-text-color-secondary, var(--color-palette-909399));
}

.warn-text {
  color: var(--el-color-warning, var(--color-palette-e6a23c));
}

.preview-body {
  display: flex;
  gap: 14px;
  height: 66vh;
}

.pdf-pane {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  background: var(--el-fill-color, var(--color-palette-f5f7fa));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
}

.pdf-frame {
  width: 100%;
  height: 100%;
  border: 0;
}

.field-pane {
  display: flex;
  flex-direction: column;
  width: 330px;
  flex-shrink: 0;
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  overflow: hidden;
}

.field-pane__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 12px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary, var(--color-palette-303133));
  background: var(--el-fill-color-lighter, var(--color-palette-f7f7fa));
  border-bottom: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
}

.tip-icon {
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  cursor: help;
}

.field-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.field-item {
  padding: 8px 10px;
  margin-bottom: 6px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 6px;

  &:last-child {
    margin-bottom: 0;
  }
}

.field-item__top {
  display: flex;
  align-items: center;
  gap: 8px;
}

.field-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  flex-shrink: 0;
  font-size: 11px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
  background: var(--el-fill-color, var(--color-palette-f5f7fa));
  border-radius: 50%;
}

.field-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--el-text-color-primary, var(--color-palette-303133));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.field-item__sub {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 4px;
  padding-left: 26px;
  font-size: 12px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));

  code {
    overflow: hidden;
    font-family: var(--el-font-family-mono, monospace);
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.field-page {
  flex-shrink: 0;
}
</style>
