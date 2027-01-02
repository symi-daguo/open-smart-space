<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <ContentWrap v-if="!loading" class="current-project">
    <el-empty
      v-if="!project"
      :image-size="64"
      description="当前没有在建项目"
      class="current-project__empty"
    >
      <el-button link type="primary" @click="goList">查看全部项目</el-button>
    </el-empty>

    <div v-else class="current-project__body">
      <ProjectCover
        :name="project.name"
        :project-id="project.id"
        :cover-url="project.coverUrl || undefined"
        variant="hero"
        class="current-project__cover"
      />

      <div class="current-project__main">
        <div class="current-project__head">
          <div class="current-project__titles">
            <div class="current-project__name" :title="project.name">{{ project.name }}</div>
            <div class="current-project__meta">
              <span v-if="project.projectNo">{{ project.projectNo }}</span>
              <span v-if="project.customerName">客户：{{ project.customerName }}</span>
              <span v-if="project.managerName">负责人：{{ project.managerName }}</span>
            </div>
          </div>

          <!-- 进度环：SVG 原生进度条语义，数字等宽 -->
          <div
            class="current-project__ring"
            role="progressbar"
            :aria-valuenow="Number(project.progress ?? 0)"
            aria-valuemin="0"
            aria-valuemax="100"
          >
            <svg viewBox="0 0 84 84" class="current-project__ring-svg">
              <circle cx="42" cy="42" r="34" class="current-project__ring-track" />
              <circle
                cx="42"
                cy="42"
                r="34"
                class="current-project__ring-bar"
                :stroke-dasharray="circumference"
                :stroke-dashoffset="ringOffset"
              />
            </svg>
            <span class="current-project__ring-num">{{ project.progress ?? 0 }}%</span>
          </div>
        </div>

        <div class="current-project__info">
          <span class="current-project__date" :class="dateHintClass">
            <Icon icon="ep:calendar" :size="13" />
            {{ endDateText }}
          </span>
          <span v-if="dateHint" class="current-project__date-hint">{{ dateHint }}</span>
        </div>

        <div class="current-project__next">
          <template v-if="project.nextTask">
            <span class="current-project__next-label">下一项待办</span>
            <span class="current-project__next-task">
              {{ project.nextTask.stageName }} · {{ project.nextTask.action }}
            </span>
            <el-tag :type="taskTagType" effect="light" round size="small">
              {{ taskStatusText }}
            </el-tag>
          </template>
          <span v-else class="current-project__next-task is-idle">暂无待办</span>
        </div>

        <div class="current-project__actions">
          <el-button type="primary" @click="goOverview">项目总览</el-button>
          <el-button @click="goMatrix">施工看板</el-button>
        </div>
      </div>
    </div>
  </ContentWrap>

  <!-- 加载骨架：首屏主卡先占住位置，避免数据回来时整页跳动 -->
  <ContentWrap v-else v-loading="loading" class="current-project current-project--skeleton">
    <div class="current-project__body">
      <div class="current-project__cover" />
      <div class="current-project__main">
        <el-skeleton :rows="3" animated />
      </div>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import ProjectCover from '@/components/ProjectCover/index.vue'
import type { WorkbenchCurrentProject } from '@/api/saas/stats'

defineOptions({ name: 'WorkbenchCurrentProjectCard' })

const props = defineProps<{
  project: WorkbenchCurrentProject | null
  loading?: boolean
}>()

const router = useRouter()

const R = 34
const circumference = 2 * Math.PI * R

const ringOffset = computed(() => {
  const p = Math.min(100, Math.max(0, Number(props.project?.progress ?? 0)))
  return circumference * (1 - p / 100)
})

const endDateText = computed(() => {
  if (!props.project?.planEndDate) return '未排期'
  return `计划完工：${props.project.planEndDate}`
})

/** 逾期 / 临近提示，全部基于真实 planEndDate；未排期不给提示 */
const dateHint = computed(() => {
  const end = props.project?.planEndDate
  if (!end) return ''
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const endDate = new Date(end)
  const diff = Math.round((endDate.getTime() - today.getTime()) / 86400000)
  if (diff < 0) return `已逾期 ${Math.abs(diff)} 天`
  if (diff <= 7) return `${diff} 天后完工`
  return ''
})

const dateHintClass = computed(() => {
  const end = props.project?.planEndDate
  if (!end) return ''
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return new Date(end) < today ? 'is-overdue' : 'is-near'
})

const TASK_STATUS: Record<number, { text: string; type: 'info' | 'warning' | 'success' | 'primary' }> = {
  0: { text: '待开始', type: 'info' },
  1: { text: '进行中', type: 'warning' },
  2: { text: '已完成', type: 'success' },
  3: { text: '已验收', type: 'primary' },
  4: { text: '已归档', type: 'info' }
}

const taskStatusText = computed(() => {
  const s = props.project?.nextTask?.status
  return s == null ? '' : (TASK_STATUS[s]?.text ?? '未知')
})

const taskTagType = computed(() => {
  const s = props.project?.nextTask?.status
  return s == null ? 'info' : (TASK_STATUS[s]?.type ?? 'info')
})

const goList = () => router.push({ path: '/project/list' })
const goOverview = () =>
  props.project && router.push({ path: '/project/list', query: { overview: props.project.id } })
const goMatrix = () =>
  props.project && router.push({ path: '/project/list', query: { matrix: props.project.id } })
</script>

<style lang="scss" scoped>
.current-project {
  &__body {
    display: flex;
    gap: 16px;
    align-items: stretch;
  }

  &__cover {
    flex: 0 0 220px;
    width: 220px;
  }

  &__main {
    flex: 1 1 0;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  &__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
  }

  &__titles {
    min-width: 0;
  }

  &__name {
    font-size: 18px;
    font-weight: 700;
    color: var(--symi-ink, var(--color-palette-1f2937));
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__meta {
    display: flex;
    flex-wrap: wrap;
    gap: 12px;
    margin-top: 6px;
    font-size: 12px;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }

  &__ring {
    position: relative;
    flex: none;
    width: 72px;
    height: 72px;
  }

  &__ring-svg {
    width: 100%;
    height: 100%;
    transform: rotate(-90deg);
  }

  &__ring-track {
    fill: none;
    stroke: var(--symi-border, var(--color-palette-e6dfd3));
    stroke-width: 7;
  }

  &__ring-bar {
    fill: none;
    stroke: var(--symi-brand, var(--color-palette-2157ac));
    stroke-width: 7;
    stroke-linecap: round;
    transition: stroke-dashoffset 0.3s ease;
  }

  &__ring-num {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 14px;
    font-weight: 700;
    color: var(--symi-ink, var(--color-palette-1f2937));
    font-variant-numeric: tabular-nums;
  }

  &__info {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  &__date {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    font-size: 13px;
    color: var(--symi-ink, var(--color-palette-1f2937));
    font-variant-numeric: tabular-nums;

    &.is-overdue {
      color: var(--color-palette-f56c6c);
    }

    &.is-near {
      color: var(--color-palette-e6a23c);
    }
  }

  &__date-hint {
    font-size: 12px;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }

  &__next {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    font-size: 13px;
    color: var(--symi-ink, var(--color-palette-1f2937));
  }

  &__next-label {
    font-size: 12px;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }

  &__next-task {
    &.is-idle {
      color: var(--symi-muted, var(--color-palette-6b7280));
    }
  }

  &__actions {
    display: flex;
    gap: 10px;
    margin-top: auto;
  }

  &__empty {
    padding: 8px 0;
  }

  &--skeleton {
    min-height: 168px;
  }
}

@media (max-width: 1100px) {
  .current-project__body {
    flex-direction: column;
  }

  .current-project__cover {
    flex: none;
    width: 100%;
  }
}
</style>
