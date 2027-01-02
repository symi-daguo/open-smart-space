<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="field-col">
    <div class="field-head">
      <span>第 {{ pageNo }} 页字段</span>
      <span class="field-total">共 {{ total }} 个</span>
    </div>

    <div v-if="fields.length === 0" class="field-empty">
      在左侧底图上按住拖拽，画一个框就能新增字段
    </div>

    <div v-else class="field-list">
      <div
        v-for="field in fields"
        :key="field.key"
        class="field-item"
        :class="{ active: field.key === selectedKey }"
        @click="emit('select', field.key)"
      >
        <div class="field-title">
          <span class="field-label">{{ field.label || field.key }}</span>
          <el-tag size="small" effect="plain">{{ CONTRACT_FIELD_TYPES[field.type] }}</el-tag>
        </div>
        <div class="field-key">{{ field.key }}</div>
        <div class="field-coord">
          {{ field.x.toFixed(1) }}%, {{ field.y.toFixed(1) }}% ·
          {{ field.width.toFixed(1) }}%×{{ field.height.toFixed(1) }}%
        </div>
        <div class="field-ops">
          <el-button link type="primary" @click.stop="emit('edit', field)">编辑</el-button>
          <el-button link type="danger" @click.stop="emit('remove', field.key)">删除</el-button>
        </div>
      </div>
    </div>

    <div v-if="hint" class="pdf-hint">{{ hint }}</div>
  </div>
</template>

<script setup lang="ts">
import { CONTRACT_FIELD_TYPES, type TemplateFieldVO } from '@/api/saas/contract'

defineOptions({ name: 'ContractFieldList' })

defineProps({
  fields: { type: Array as () => TemplateFieldVO[], default: () => [] },
  total: { type: Number, default: 0 },
  selectedKey: { type: String, default: '' },
  pageNo: { type: Number, default: 1 },
  /** 选中字段的 PDF 点坐标提示（A4 折算），空则不显示 */
  hint: { type: String, default: '' }
})

const emit = defineEmits<{
  (e: 'select', key: string): void
  (e: 'edit', field: TemplateFieldVO): void
  (e: 'remove', key: string): void
}>()
</script>

<style lang="scss" scoped>
.field-col {
  width: 300px;
  flex-shrink: 0;
  max-height: 62vh;
  overflow: auto;
  border-left: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  padding-left: 16px;
}

.field-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 8px;
}

.field-total {
  font-size: 12px;
  font-weight: 400;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.field-empty {
  padding: 24px 12px;
  border: 1px dashed var(--border-strong, var(--color-palette-d8d8e4));
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.6;
  text-align: center;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.field-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.field-item {
  padding: 8px 12px;
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;

  &:hover,
  &.active {
    border-color: var(--brand-primary, var(--color-palette-2157ac));
    background: var(--state-info-bg);
  }
}

.field-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.field-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.field-key {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-family: var(--el-font-family-mono, monospace);
}

.field-coord {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
  font-variant-numeric: tabular-nums;
}

.field-ops {
  display: flex;
  justify-content: flex-end;
  margin-top: 4px;
}

.pdf-hint {
  margin-top: 12px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--color-palette-5a5b75);
  background: var(--surface-subtle, var(--color-palette-f7f7fa));
}
</style>
