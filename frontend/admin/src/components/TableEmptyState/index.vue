<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->
<script setup lang="ts">
import { computed, useSlots } from 'vue'
import { useRouter } from 'vue-router'
import { Icon } from '@/components/Icon'
import { triggerAppRefresh, uiFeedback } from '@/utils/uiFeedback'

defineOptions({ name: 'TableEmptyState' })

const router = useRouter()
const slots = useSlots()
const error = computed(() => uiFeedback.error)

const variant = computed<'empty' | 'offline' | 'timeout' | 'forbidden' | 'error'>(() => {
  if (!error.value) return 'empty'
  if (error.value.type === 'offline') return 'offline'
  if (error.value.type === 'timeout') return 'timeout'
  if (error.value.type === 'forbidden') return 'forbidden'
  return 'error'
})

const title = computed(() => {
  switch (variant.value) {
    case 'offline':
      return '网络已断开，暂时无法加载'
    case 'timeout':
      return '请求超时，暂时无法加载'
    case 'forbidden':
      return '暂无访问权限'
    case 'error':
      return '数据加载失败'
    default:
      return '暂无数据'
  }
})

const description = computed(() => {
  switch (variant.value) {
    case 'offline':
      return '请检查网络连接后重新加载；已加载的其他内容仍可查看。'
    case 'timeout':
      return '服务响应超时，请稍后重试；已加载的其他内容不会被清空。'
    case 'forbidden':
      return '当前账号无权查看这份数据，请联系管理员开通对应菜单或数据权限后重新加载。'
    case 'error':
      return '服务暂时不可用或返回异常，请稍后重试；已加载的其他内容不会被清空。'
    default:
      return '当前条件下没有可展示的数据，可调整筛选条件或刷新列表。'
  }
})

const icon = computed(() => {
  switch (variant.value) {
    case 'offline':
      return 'ep:disconnected'
    case 'timeout':
      return 'ep:timer'
    case 'forbidden':
      return 'ep:lock'
    case 'error':
      return 'ep:warning'
    default:
      return 'ep:document'
  }
})

const hasCustomEmpty = computed(() => variant.value === 'empty' && !!slots.default)

const primaryText = computed(() => (variant.value === 'forbidden' ? '返回首页' : '重新加载'))
const secondaryText = computed(() => (variant.value === 'forbidden' ? '重新加载' : ''))

const handlePrimary = () => {
  if (variant.value === 'forbidden') {
    router.push('/')
    return
  }
  triggerAppRefresh()
}

const handleSecondary = () => {
  triggerAppRefresh()
}
</script>

<template>
  <slot v-if="hasCustomEmpty" />
  <div
    v-else
    class="table-empty-state"
    :class="`table-empty-state--${variant}`"
    role="status"
    aria-live="polite"
  >
    <span class="table-empty-state__icon" aria-hidden="true">
      <Icon :icon="icon" :size="26" />
    </span>
    <strong class="table-empty-state__title">{{ title }}</strong>
    <p class="table-empty-state__desc">{{ description }}</p>
    <div class="table-empty-state__actions">
      <el-button type="primary" plain size="small" @click="handlePrimary">
        {{ primaryText }}
      </el-button>
      <el-button v-if="secondaryText" size="small" @click="handleSecondary">
        {{ secondaryText }}
      </el-button>
    </div>
  </div>
</template>

<style scoped>
.table-empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 28px 16px;
  text-align: center;
}

.table-empty-state__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  margin-bottom: 10px;
  color: var(--color-text-secondary, var(--el-text-color-secondary));
  background: var(--color-surface-2, var(--el-fill-color-light));
  border-radius: var(--radius-full, 9999px);
}

.table-empty-state--error .table-empty-state__icon,
.table-empty-state--timeout .table-empty-state__icon {
  color: var(--color-warning-foreground, var(--el-color-warning));
  background: var(--color-warning-bg, var(--el-color-warning-light-9));
}

.table-empty-state--offline .table-empty-state__icon {
  color: var(--color-danger-foreground, var(--el-color-danger));
  background: var(--color-danger-bg, var(--el-color-danger-light-9));
}

.table-empty-state--forbidden .table-empty-state__icon {
  color: var(--color-info-foreground, var(--el-text-color-secondary));
  background: var(--color-info-bg, var(--el-color-info-light-9));
}

.table-empty-state__title {
  margin-bottom: 6px;
  font-size: var(--text-base, 14px);
  font-weight: 600;
  color: var(--color-text, var(--el-text-color-primary));
}

.table-empty-state__desc {
  max-width: 460px;
  margin: 0 0 14px;
  font-size: var(--text-xs, 12px);
  line-height: 1.6;
  color: var(--color-text-secondary, var(--el-text-color-secondary));
}

.table-empty-state__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
}

@media (width <= 640px) {
  .table-empty-state__actions :deep(.el-button) {
    min-width: 96px;
    min-height: var(--touch-min, 44px);
  }
}
</style>
