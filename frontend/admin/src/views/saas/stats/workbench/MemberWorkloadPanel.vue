<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="workload">
    <div class="block-head">
      <div class="block-head__title">成员工作量</div>
      <div class="block-head__hint">按未完成施工任务排序；点击成员查看任务明细</div>
    </div>

    <div v-loading="loading" class="workload__body">
      <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" class="workload__error">
        <el-button link type="primary" @click="load">重试</el-button>
      </el-alert>

      <el-empty v-else-if="!loading && rows.length === 0" :image-size="56" description="暂无任务数据" />

      <button
        v-for="row in rows"
        :key="row.userId"
        type="button"
        class="workload__row"
        :aria-label="`${row.userName || '成员'}，未完成 ${row.unfinishedTasks} 项`"
        @click="openMember(row)"
      >
        <span class="workload__name">{{ row.userName || '未命名成员' }}</span>
        <span class="workload__bar">
          <span class="workload__bar-fill" :style="{ width: barWidth(row) }" />
        </span>
        <span class="workload__nums">
          <span class="workload__unfinished">{{ row.unfinishedTasks }}</span>
          <span class="workload__total">/ {{ row.totalTasks }} 项</span>
          <span class="workload__projects">管理 {{ row.managingProjects }} 项</span>
        </span>
      </button>
    </div>

    <el-drawer v-model="drawerOpen" :title="drawerTitle" size="min(380px, calc(100vw - 16px))" append-to-body destroy-on-close>
      <div v-if="drawerLoading" v-loading="true" class="workload__drawer-loading" />
      <template v-else>
        <el-alert
          v-if="drawerError"
          type="warning"
          :closable="false"
          show-icon
          :title="drawerError"
          class="workload__drawer-error"
        >
          <el-button link type="primary" @click="reloadMemberTasks">重试</el-button>
        </el-alert>
        <template v-else>
          <el-radio-group v-model="filter" size="small" class="workload__filter">
            <el-radio-button :value="false">未完成</el-radio-button>
            <el-radio-button :value="true">全部</el-radio-button>
          </el-radio-group>

          <el-empty v-if="filteredTasks.length === 0" :image-size="56" description="暂无任务" />
          <div v-else class="workload__tasks">
            <div v-for="task in filteredTasks" :key="task.id" class="workload__task">
              <div class="workload__task-main">
                <span class="workload__task-name">
                  {{ task.projectName || '未关联项目' }} · {{ task.stageName }} {{ task.action }}
                </span>
                <span class="workload__task-time">{{ taskTimeText(task) }}</span>
              </div>
              <el-tag :type="taskTagType(task.status)" effect="light" round size="small">
                {{ taskStatusText(task.status) }}
              </el-tag>
            </div>
          </div>
        </template>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getMemberTasks, getMemberWorkload, type MemberTask, type MemberWorkload } from '@/api/saas/stats'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'WorkbenchMemberWorkloadPanel' })

const loading = ref(false)
const error = ref('')
const rows = ref<MemberWorkload[]>([])

const drawerOpen = ref(false)
const drawerLoading = ref(false)
const drawerError = ref('')
const current = ref<MemberWorkload | null>(null)
const tasks = ref<MemberTask[]>([])
const filter = ref(false)

const maxUnfinished = computed(() =>
  rows.value.reduce((max, r) => Math.max(max, Number(r.unfinishedTasks ?? 0)), 0)
)

const barWidth = (row: MemberWorkload) => {
  const max = maxUnfinished.value
  if (max <= 0) return '0%'
  return `${(Number(row.unfinishedTasks ?? 0) / max) * 100}%`
}

const drawerTitle = computed(() => (current.value?.userName ? `${current.value.userName} 的任务` : '任务明细'))

const filteredTasks = computed(() =>
  filter.value ? tasks.value : tasks.value.filter((t) => Number(t.status ?? 0) < 2)
)

const TASK_STATUS: Record<number, { text: string; type: 'info' | 'warning' | 'success' | 'primary' }> = {
  0: { text: '待开始', type: 'info' },
  1: { text: '进行中', type: 'warning' },
  2: { text: '已完成', type: 'success' },
  3: { text: '已验收', type: 'primary' },
  4: { text: '已归档', type: 'info' }
}

const taskStatusText = (s?: number) => (s == null ? '' : TASK_STATUS[s]?.text ?? '未知')
const taskTagType = (s?: number) => (s == null ? 'info' : (TASK_STATUS[s]?.type ?? 'info'))

const taskTimeText = (task: MemberTask) => {
  if (task.startTime) return formatDate(task.startTime, 'YYYY-MM-DD')
  return '未排期'
}

const load = async () => {
  loading.value = true
  error.value = ''
  try {
    rows.value = (await getMemberWorkload()) || []
  } catch (e: any) {
    error.value = e?.message || '成员工作量加载失败'
    rows.value = []
  } finally {
    loading.value = false
  }
}

const reloadMemberTasks = async () => {
  if (!current.value) return
  drawerLoading.value = true
  drawerError.value = ''
  try {
    tasks.value = (await getMemberTasks(current.value.userId)) || []
  } catch (e: any) {
    tasks.value = []
    drawerError.value = e?.message || '成员任务明细加载失败，请重试'
  } finally {
    drawerLoading.value = false
  }
}

const openMember = (row: MemberWorkload) => {
  current.value = row
  drawerOpen.value = true
  tasks.value = []
  drawerError.value = ''
  filter.value = false
  reloadMemberTasks()
}

onMounted(load)
</script>

<style lang="scss" scoped>
.workload {
  &__body {
    display: flex;
    flex-direction: column;
    gap: 8px;
    min-height: 80px;
  }

  &__error {
    margin-bottom: 8px;
  }

  &__row {
    display: grid;
    grid-template-columns: 120px minmax(0, 1fr) auto;
    gap: 10px;
    align-items: center;
    width: 100%;
    min-height: 44px;
    padding: 10px 12px;
    text-align: left;
    cursor: pointer;
    background: var(--symi-surface, var(--color-palette-fffdf9));
    border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
    border-radius: var(--symi-radius, 14px);
    transition: border-color 0.12s ease;

    &:hover,
    &:focus-visible {
      border-color: var(--symi-brand, var(--color-palette-2157ac));
      outline: 2px solid color-mix(in srgb, var(--symi-brand, var(--color-palette-2157ac)) 35%, transparent);
      outline-offset: 1px;
    }
  }

  &__drawer-error {
    margin-bottom: 12px;
  }

  &__name {
    font-size: 13px;
    color: var(--symi-ink, var(--color-palette-1f2937));
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__bar {
    height: 8px;
    overflow: hidden;
    background: var(--symi-surface-2, var(--color-palette-faf7f1));
    border-radius: 4px;
  }

  &__bar-fill {
    display: block;
    height: 100%;
    background: var(--symi-brand, var(--color-palette-2157ac));
    border-radius: 4px;
  }

  &__nums {
    display: inline-flex;
    gap: 6px;
    align-items: baseline;
    font-variant-numeric: tabular-nums;
  }

  &__unfinished {
    font-size: 15px;
    font-weight: 700;
    color: var(--symi-brand, var(--color-palette-2157ac));
  }

  &__total,
  &__projects {
    font-size: 11px;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }

  &__filter {
    margin-bottom: 12px;
  }

  &__tasks {
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  &__task {
    display: flex;
    gap: 10px;
    align-items: center;
    justify-content: space-between;
    padding: 10px 12px;
    background: var(--symi-surface-2, var(--color-palette-faf7f1));
    border-radius: 10px;
  }

  &__task-main {
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 3px;
  }

  &__task-name {
    font-size: 13px;
    color: var(--symi-ink, var(--color-palette-1f2937));
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__task-time {
    font-size: 11px;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }

  &__drawer-loading {
    min-height: 160px;
  }
}

@media (max-width: 1100px) {
  .workload__row {
    grid-template-columns: 100px minmax(0, 1fr) auto;
  }
}
</style>
