<template>
  <div class="alert-panel">
    <div class="block-head">
      <div class="block-head__title">需要关注</div>
      <div class="block-head__hint">超时工单 / 库存告急 / 签约未回款</div>
    </div>

    <div v-loading="loading" class="alert-list">
      <el-empty
        v-if="!loading && alerts.length === 0"
        :image-size="60"
        description="没有需要处理的事"
      />
      <div
        v-for="(item, index) in alerts"
        :key="index"
        class="alert-item"
        :class="`is-level-${item.level}`"
        @click="go(item)"
      >
        <span class="alert-item__tag">{{ typeLabel(item.type) }}</span>
        <div class="alert-item__body">
          <div class="alert-item__title" :title="item.title">{{ item.title }}</div>
          <div v-if="item.content" class="alert-item__content">{{ item.content }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import type { WorkbenchAlert } from '@/api/saas/stats'

defineOptions({ name: 'WorkbenchAlertPanel' })

defineProps<{
  alerts: WorkbenchAlert[]
  loading?: boolean
}>()

const router = useRouter()

const TYPE_LABELS: Record<number, string> = {
  1: '超时工单',
  2: '库存',
  3: '未回款'
}

/**
 * 告警类型 → 目标页面
 *
 * 后端只给 type，路由留在前端：后端写死 '/aftersale/list' 之后，
 * 前端改一次路径这批告警就全成死链，而且后端不该知道前端的路由表。
 */
const TYPE_PATHS: Record<number, string> = {
  1: '/aftersale/list',
  2: '/stock/balance',
  3: '/project/list'
}

const typeLabel = (type: number) => TYPE_LABELS[type] || '提醒'

const go = (item: WorkbenchAlert) => {
  const path = TYPE_PATHS[item.type]
  if (path) {
    router.push({ path })
  }
}
</script>

<style lang="scss" scoped>
.block-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 8px;

  &__title {
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary, #303133);
  }

  &__hint {
    flex: 1;
    font-size: 12px;
    color: var(--el-text-color-placeholder, #a8abb2);
  }
}

.alert-list {
  min-height: 100px;
}

.alert-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 8px 12px;
  margin-bottom: 8px;
  cursor: pointer;
  background: var(--state-warning-bg);
  border: 1px solid #f7e2c4;
  border-radius: 8px;

  &:hover {
    border-color: #f5c98b;
  }

  /* 严重（超时工单）用红色，其余用橙色：全都红等于全都是警告 */
  &.is-level-3 {
    background: var(--state-danger-bg);
    border-color: #f8d7d7;
  }

  &__tag {
    flex: none;
    padding: 0 8px;
    font-size: 11px;
    line-height: 18px;
    color: #b26a00;
    background: var(--state-warning-bg);
    border-radius: 4px;
  }

  &.is-level-3 &__tag {
    color: #c45656;
    background: var(--state-danger-bg);
  }

  &__body {
    flex: 1;
    min-width: 0;
  }

  &__title {
    overflow: hidden;
    font-size: 12px;
    color: var(--el-text-color-primary, #303133);
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__content {
    margin-top: 4px;
    font-size: 11px;
    color: var(--el-text-color-secondary, #909399);
  }
}
</style>
