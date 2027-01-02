<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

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
      <button
        v-for="(item, index) in alerts"
        :key="index"
        type="button"
        class="alert-item"
        :class="`is-level-${item.level}`"
        @click="openAlert(item)"
      >
        <span class="alert-item__tag">{{ typeLabel(item.type) }}</span>
        <div class="alert-item__body">
          <div class="alert-item__title" :title="item.title">{{ item.title }}</div>
          <div v-if="item.content" class="alert-item__content">{{ item.content }}</div>
        </div>
      </button>
    </div>

    <el-drawer v-model="drawerOpen" :title="current ? typeLabel(current.type) : '告警详情'" size="min(360px, calc(100vw - 16px))" append-to-body destroy-on-close>
      <div v-if="current" class="alert-detail">
        <el-tag :type="levelTagType(current.level)" effect="light" round size="small">
          {{ levelLabel(current.level) }}
        </el-tag>
        <div class="alert-detail__title">{{ current.title }}</div>
        <div v-if="current.content" class="alert-detail__content">{{ current.content }}</div>
        <div class="alert-detail__actions">
          <el-button type="primary" @click="goTarget">前往处理</el-button>
          <el-button @click="drawerOpen = false">关闭</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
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

const LEVEL_LABELS: Record<number, string> = {
  1: '提醒',
  2: '警告',
  3: '严重'
}

/**
 * 告警类型 → 目标页面
 *
 * 后端只给 type，路由留在前端：后端写死 '/aftersale/list' 之后，
 * 前端改一次路径这批告警就全成死链，而且后端不该知道前端的路由表。
 */
const TYPE_PATHS: Record<number, { path: string; idParam?: string }> = {
  1: { path: '/aftersale/list', idParam: 'id' },
  2: { path: '/stock/balance', idParam: 'id' },
  3: { path: '/project/list', idParam: 'overview' }
}

const drawerOpen = ref(false)
const current = ref<WorkbenchAlert | null>(null)

const typeLabel = (type: number) => TYPE_LABELS[type] || '提醒'
const levelLabel = (level: number) => LEVEL_LABELS[level] || '警告'
const levelTagType = (level: number): 'info' | 'warning' | 'danger' | 'primary' =>
  level === 3 ? 'danger' : level === 2 ? 'warning' : 'info'

const openAlert = (item: WorkbenchAlert) => {
  current.value = item
  drawerOpen.value = true
}

const goTarget = () => {
  const item = current.value
  if (!item) return
  const target = TYPE_PATHS[item.type]
  if (!target) return
  router.push({
    path: target.path,
    query: target.idParam && item.targetId ? { [target.idParam]: item.targetId } : undefined
  })
  drawerOpen.value = false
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
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }

  &__hint {
    flex: 1;
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

.alert-list {
  min-height: 100px;
}

.alert-item {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  width: 100%;
  min-height: 44px;
  padding: 10px 12px;
  margin-bottom: 8px;
  text-align: left;
  cursor: pointer;
  background: var(--state-warning-bg);
  border: 1px solid var(--color-palette-f7e2c4);
  border-radius: 8px;

  &:hover,
  &:focus-visible {
    border-color: var(--color-palette-f5c98b);
    outline: 2px solid rgb(245 201 139 / 60%);
    outline-offset: 1px;
  }

  /* 严重（超时工单）用红色，其余用橙色：全都红等于全都是警告 */
  &.is-level-3 {
    background: var(--state-danger-bg);
    border-color: var(--color-palette-f8d7d7);
  }

  &__tag {
    flex: none;
    padding: 0 8px;
    font-size: 11px;
    line-height: 18px;
    color: var(--color-palette-b26a00);
    background: var(--state-warning-bg);
    border-radius: 4px;
  }

  &.is-level-3 &__tag {
    color: var(--color-palette-c45656);
    background: var(--state-danger-bg);
  }

  &__body {
    flex: 1;
    min-width: 0;
  }

  &__title {
    overflow: hidden;
    font-size: 12px;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__content {
    margin-top: 4px;
    font-size: 11px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }
}

.alert-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;

  &__title {
    font-size: 15px;
    font-weight: 600;
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }

  &__content {
    font-size: 13px;
    line-height: 1.6;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__actions {
    display: flex;
    gap: 10px;
    margin-top: 8px;
  }
}
</style>
