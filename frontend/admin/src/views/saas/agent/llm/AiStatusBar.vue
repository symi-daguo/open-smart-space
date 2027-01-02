<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div data-testid="ai-status-bar" class="ai-status-bar">
    <span
      v-for="cap in caps"
      :key="cap.key"
      class="cap"
      :data-capability="cap.key"
      :data-status="cap.status"
    >
      <span class="cap-dot" :class="`is-${cap.status}`"></span>
      <span class="cap-label">{{ cap.label }}</span>
      <span class="cap-text">{{ cap.text }}</span>
    </span>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { AiCapabilityItem, AiCapabilityStatusVO, AiCapabilityStatusValue } from '@/api/saas/ai'

const props = defineProps<{
  status: AiCapabilityStatusVO | null
}>()

/** 状态缺失按 not_configured 处理；文案优先用后端 statusText */
const normalize = (
  item: AiCapabilityItem | undefined
): { status: AiCapabilityStatusValue; text: string } => {
  const status: AiCapabilityStatusValue = item?.status || 'not_configured'
  const fallback =
    status === 'available' ? '已连接' : status === 'unavailable' ? '不可用' : '未配置'
  return { status, text: item?.statusText || fallback }
}

const caps = computed(() => {
  const s = props.status
  const build = (key: 'llm' | 'asr' | 'ocr', label: string) => {
    const n = normalize(s?.[key])
    return { key, label, status: n.status, text: n.text }
  }
  return [build('llm', '大模型'), build('asr', '语音转写'), build('ocr', '票据识别')]
})
</script>

<style lang="scss" scoped>
.ai-status-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  padding: 10px 14px;
  background: var(--surface-page, var(--color-palette-f5f6fa));
  border: 1px solid var(--border-light, var(--color-palette-ebeef5));
  border-radius: 8px;
}

.cap {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-333333));
}

.cap-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--text-secondary, var(--color-palette-909399));

  &.is-available {
    background: var(--el-color-success, var(--color-palette-67c23a));
  }

  &.is-unavailable {
    background: var(--el-color-danger, var(--color-palette-f56c6c));
  }

  &.is-not_configured {
    background: var(--text-secondary, var(--color-palette-909399));
  }
}

.cap-label {
  color: var(--text-secondary, var(--color-palette-909399));
}
</style>
