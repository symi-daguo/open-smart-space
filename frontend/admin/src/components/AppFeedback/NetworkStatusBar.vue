<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->
<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from 'vue'
import { Icon } from '@/components/Icon'
import {
  clearUiError,
  reportUiError,
  triggerAppRefresh,
  uiFeedback
} from '@/utils/uiFeedback'

defineOptions({ name: 'NetworkStatusBar' })

const error = computed(() => uiFeedback.error)

const isOffline = computed(() => !uiFeedback.online || error.value?.type === 'offline')
const isForbidden = computed(() => error.value?.type === 'forbidden')
const isTimeout = computed(() => error.value?.type === 'timeout')

const visible = computed(() => isOffline.value || !!error.value)

const title = computed(() => {
  if (isOffline.value) return '网络连接已断开'
  if (isForbidden.value) return '部分数据暂无访问权限'
  if (isTimeout.value) return '数据请求超时'
  return '数据加载失败'
})

const description = computed(() => {
  if (isOffline.value) return '已加载的内容仍可查看；恢复网络后点击“重新加载”获取最新数据。'
  if (isForbidden.value) return '请联系管理员开通对应菜单或数据权限后重试；当前已加载内容不会被清空。'
  if (isTimeout.value) return '请检查网络连接后重试；当前已加载内容不会被清空。'
  return '请稍后重试；当前已加载内容不会被清空。'
})

const icon = computed(() => {
  if (isOffline.value) return 'ep:disconnected'
  if (isForbidden.value) return 'ep:lock'
  if (isTimeout.value) return 'ep:timer'
  return 'ep:warning'
})

const handleRefresh = () => {
  triggerAppRefresh()
}

const handleDismiss = () => {
  if (!isOffline.value) clearUiError()
}

const handleOffline = () => {
  uiFeedback.online = false
  reportUiError('offline', '网络连接已断开')
}

const handleOnline = () => {
  uiFeedback.online = true
  if (uiFeedback.error?.type === 'offline') clearUiError()
}

onMounted(() => {
  window.addEventListener('offline', handleOffline)
  window.addEventListener('online', handleOnline)
})

onBeforeUnmount(() => {
  window.removeEventListener('offline', handleOffline)
  window.removeEventListener('online', handleOnline)
})
</script>

<template>
  <div
    v-if="visible"
    class="app-feedback-bar"
    :class="{
      'app-feedback-bar--offline': isOffline,
      'app-feedback-bar--forbidden': isForbidden
    }"
    role="status"
    aria-live="polite"
  >
    <span class="app-feedback-bar__icon" aria-hidden="true">
      <Icon :icon="icon" :size="18" />
    </span>
    <div class="app-feedback-bar__text">
      <strong class="app-feedback-bar__title">{{ title }}</strong>
      <span class="app-feedback-bar__desc">{{ description }}</span>
    </div>
    <div class="app-feedback-bar__actions">
      <el-button type="primary" size="small" @click="handleRefresh">重新加载</el-button>
      <el-button v-if="!isOffline" text size="small" aria-label="关闭提示" @click="handleDismiss">
        关闭
      </el-button>
    </div>
  </div>
</template>

<style scoped>
.app-feedback-bar {
  position: sticky;
  top: 0;
  z-index: var(--z-sticky, 10);
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  margin-bottom: 12px;
  color: var(--color-warning-foreground, var(--el-color-warning));
  background: var(--color-warning-bg, var(--el-color-warning-light-9));
  border: 1px solid var(--color-border, var(--el-border-color));
  border-radius: var(--radius-md, 8px);
}

.app-feedback-bar--offline {
  color: var(--color-danger-foreground, var(--el-color-danger));
  background: var(--color-danger-bg, var(--el-color-danger-light-9));
}

.app-feedback-bar--forbidden {
  color: var(--color-info-foreground, var(--el-text-color-secondary));
  background: var(--color-info-bg, var(--el-color-info-light-9));
}

.app-feedback-bar__icon {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
}

.app-feedback-bar__text {
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  min-width: 0;
  gap: 2px 10px;
  align-items: baseline;
}

.app-feedback-bar__title {
  flex: none;
  font-size: var(--text-sm, 13px);
  font-weight: 600;
}

.app-feedback-bar__desc {
  min-width: 0;
  font-size: var(--text-xs, 12px);
  line-height: 1.5;
  color: var(--color-text-regular, var(--el-text-color-regular));
}

.app-feedback-bar__actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 4px;
}

@media (width <= 640px) {
  .app-feedback-bar {
    align-items: flex-start;
    flex-wrap: wrap;
  }

  .app-feedback-bar__actions {
    width: 100%;
    justify-content: flex-end;
  }

  .app-feedback-bar__actions :deep(.el-button) {
    min-height: var(--touch-min, 44px);
  }
}
</style>
