<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    浮窗头部：设备名 + 状态徽章 + 关闭

    <p>单独拆出来是因为浮窗那个文件已经贴着 300 行上限（项目硬约束），
    头部又是一块能独立成立的 UI，不值得为了行数把注释和样式压成一行行。
  -->
  <header class="dph">
    <div class="dph__id">
      <h3 class="dph__name">{{ title }}</h3>
      <span v-if="showBadge" class="dph__badge" :class="{ 'is-off': offline }">
        {{ offline ? '离线' : stateText || '—' }}
      </span>
    </div>
    <button ref="btn" class="dph__close" type="button" aria-label="关闭" @click="emit('close')">
      <Icon icon="mdi:close" :size="17" />
    </button>
  </header>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'

defineOptions({ name: 'DevicePopupHead' })

const props = defineProps<{
  title: string
  /** 后端拼好的状态文案：开 · 59% / 关 / 26°C */
  stateText?: string
  /** 是否有设备状态（没有视觉状态的点位不显示徽章） */
  showBadge?: boolean
  /** 设备不可用：徽章换成红色「离线」，比显示一个过期的状态可信 */
  offline?: boolean
}>()

const emit = defineEmits<{ close: [] }>()

const btn = ref<HTMLElement>()
const showBadge = computed(() => Boolean(props.showBadge))

/** 打开浮窗时把焦点放到关闭按钮（Esc 之外的第二条退出路径） */
defineExpose({ focusClose: () => btn.value?.focus() })
</script>

<style scoped>
.dph {
  display: flex;
  flex-shrink: 0;
  gap: 10px;
  align-items: flex-start;
  justify-content: space-between;
  padding: 14px 10px 12px 20px;
  border-bottom: 1px solid var(--border-base);
}

.dph__id {
  min-width: 0;
  padding-top: 4px;
}

.dph__name {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  overflow-wrap: anywhere;
}

.dph__badge {
  display: inline-block;
  margin-top: 5px;
  padding: 1px 8px;
  font-size: 11px;
  color: var(--accent-text);
  background: var(--state-info-bg);
  border-radius: 999px;

  &.is-off {
    color: var(--danger-text);
    background: var(--state-danger-bg);
  }
}

/* 44×44 才够手指点；视觉上用透明底，hover 才浮出浅底 */
.dph__close {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  color: var(--text-secondary);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 12px;
  transition: color 140ms ease, background 140ms ease;

  &:hover {
    color: var(--text-primary);
    background: var(--surface-hover);
  }

  &:focus-visible {
    outline: 2px solid var(--brand-primary);
    outline-offset: -2px;
  }
}
</style>
