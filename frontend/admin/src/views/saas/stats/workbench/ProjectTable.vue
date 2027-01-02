<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="project-table">
    <div class="block-head">
      <div class="block-head__title">在建项目 Top 10</div>
      <div class="block-head__hint">按金额倒序；进度 = 已完成施工任务 / 总任务</div>
      <el-button link type="primary" @click="goList">全部项目</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="projects"
      size="small"
      :show-header="projects.length > 0"
      empty-text="暂无在建项目"
      row-key="id"
    >
      <el-table-column prop="name" label="项目" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <el-link type="primary" :underline="false" @click="goDetail(row)">{{ row.name }}</el-link>
        </template>
      </el-table-column>
      <el-table-column prop="customerName" label="客户" min-width="110" show-overflow-tooltip>
        <template #default="{ row }">{{ row.customerName || '—' }}</template>
      </el-table-column>
      <el-table-column label="进度" width="150">
        <template #default="{ row }">
          <el-progress :percentage="Number(row.progress ?? 0)" :stroke-width="8" :show-text="false" />
          <span class="progress-text">{{ row.progress ?? 0 }}%</span>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="120" align="right">
        <template #default="{ row }">¥{{ money(row.amount) }}</template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import type { WorkbenchProject } from '@/api/saas/stats'
import { formatAmount } from '@/utils/format'

defineOptions({ name: 'WorkbenchProjectTable' })

defineProps<{
  projects: WorkbenchProject[]
  loading?: boolean
}>()

const router = useRouter()

const money = (value?: number) =>
  formatAmount(value)

const goList = () => router.push({ path: '/project/list' })

/**
 * 点项目名进项目总览（列表页支持 ?overview=<id> 定位）
 */
const goDetail = (row: WorkbenchProject) =>
  router.push({ path: '/project/list', query: { overview: row.id } })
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

.progress-text {
  margin-left: 8px;
  font-size: 11px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
  font-variant-numeric: tabular-nums;
}
</style>
