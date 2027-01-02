<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->
<script setup lang="ts">
import { onErrorCaptured, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Icon } from '@/components/Icon'
import { triggerAppRefresh } from '@/utils/uiFeedback'

defineOptions({ name: 'RouteErrorBoundary' })

const route = useRoute()
const router = useRouter()
const error = ref<Error | null>(null)

onErrorCaptured((err, _instance, info) => {
  error.value = err instanceof Error ? err : new Error(String(err))
  console.error('[route-error-boundary]', err, info)
  return false
})

watch(
  () => route.fullPath,
  () => {
    error.value = null
  }
)

const retry = () => {
  error.value = null
  triggerAppRefresh()
}

const goHome = () => {
  error.value = null
  router.push('/')
}
</script>

<template>
  <div v-if="error" class="route-error" role="alert">
    <div class="route-error__panel">
      <span class="route-error__icon" aria-hidden="true">
        <Icon icon="ep:warning-filled" :size="28" />
      </span>
      <h2 class="route-error__title">页面加载失败</h2>
      <p class="route-error__desc">
        当前页面渲染出现异常。可重新加载当前页，或返回首页；其他已打开页面的状态不受影响。
      </p>
      <div class="route-error__actions">
        <el-button type="primary" @click="retry">重新加载页面</el-button>
        <el-button @click="goHome">返回首页</el-button>
      </div>
    </div>
  </div>
  <slot v-else />
</template>

<style scoped>
.route-error {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 360px;
  padding: 24px;
}

.route-error__panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 100%;
  max-width: 460px;
  padding: 28px 24px;
  text-align: center;
  background: var(--color-surface, var(--el-bg-color));
  border: 1px solid var(--color-border, var(--el-border-color));
  border-radius: var(--radius-lg, 12px);
  box-shadow: var(--shadow-1);
}

.route-error__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  margin-bottom: 12px;
  color: var(--color-warning-foreground, var(--el-color-warning));
  background: var(--color-warning-bg, var(--el-color-warning-light-9));
  border-radius: var(--radius-full, 9999px);
}

.route-error__title {
  margin: 0 0 8px;
  font-size: var(--text-lg, 16px);
  font-weight: 600;
  color: var(--color-text, var(--el-text-color-primary));
}

.route-error__desc {
  margin: 0 0 18px;
  font-size: var(--text-sm, 13px);
  line-height: 1.6;
  color: var(--color-text-secondary, var(--el-text-color-secondary));
}

.route-error__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
}

@media (width <= 640px) {
  .route-error__actions :deep(.el-button) {
    min-height: var(--touch-min, 44px);
  }
}
</style>
