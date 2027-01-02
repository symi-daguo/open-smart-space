<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="timeline-wrap">
    <!-- 项目级计划条 -->
    <div class="project-bar">
      <div class="project-head">
        <span class="project-title">项目计划周期</span>
        <span v-if="rangeText" class="project-range tabular-nums">{{ rangeText }}</span>
        <span v-else class="project-range muted">未排期</span>
      </div>
      <div v-if="rangeStart && rangeEnd" class="track project-track">
        <div class="track-fill" :style="{ width: `${project.progress || 0}%` }"></div>
        <div v-if="todayPercent !== null" class="today-marker" :style="{ left: `${todayPercent}%` }" title="今天" />
      </div>
      <div v-else class="track project-track empty"><span class="empty-text">未排期：缺少计划开工 / 完工日期</span></div>
    </div>

    <div class="timeline-scroll">
      <div v-if="grouped.length === 0 && unplanned.length === 0" class="empty-block">暂无施工任务</div>

      <div v-for="group in grouped" :key="group.stageName" class="tl-row">
        <div class="tl-stage">{{ group.stageName }}</div>
        <div class="tl-track">
          <el-popover
            v-for="bar in group.bars"
            :key="bar.task.id"
            placement="top"
            :width="280"
            trigger="click"
          >
            <template #reference>
              <button
                type="button"
                class="tl-bar"
                :class="{ 'is-point': bar.point }"
                :style="{ left: `${bar.left}%`, width: bar.width ? `${bar.width}%` : '0' }"
                :aria-label="`${bar.task.stageName} · ${bar.task.action}`"
              />
            </template>
            <div class="detail">
              <div class="detail-title">{{ bar.task.stageName }} · {{ bar.task.action }}</div>
              <div class="detail-row">状态：{{ statusCfg(bar.task.status)?.label }}</div>
              <div class="detail-row">负责人：{{ ownerName(bar.task.ownerId) }}</div>
              <div class="detail-row tabular-nums">开始：{{ formatDate(bar.task.startTime, 'YYYY-MM-DD') || '未排期' }}</div>
              <div class="detail-row tabular-nums">完成：{{ formatDate(bar.task.endTime, 'YYYY-MM-DD') || '未排期' }}</div>
              <div v-if="bar.task.remark" class="detail-row">备注：{{ bar.task.remark }}</div>
            </div>
          </el-popover>
        </div>
      </div>

      <div v-if="unplanned.length" class="unplanned">
        <div class="unplanned-title">未排期任务</div>
        <el-popover v-for="task in unplanned" :key="task.id" placement="top" :width="280" trigger="click">
          <template #reference>
            <button type="button" class="unplanned-item" :aria-label="`${task.stageName} · ${task.action}`">
              <span class="up-stage">{{ task.stageName }}</span>
              <span class="up-action">{{ task.action }}</span>
              <el-tag size="small" :type="statusCfg(task.status)?.type || 'info'" effect="light">
                {{ statusCfg(task.status)?.label }}
              </el-tag>
              <span class="up-owner">{{ ownerName(task.ownerId) }}</span>
            </button>
          </template>
          <div class="detail">
            <div class="detail-title">{{ task.stageName }} · {{ task.action }}</div>
            <div class="detail-row">状态：{{ statusCfg(task.status)?.label }}</div>
            <div class="detail-row">负责人：{{ ownerName(task.ownerId) }}</div>
            <div class="detail-row">开始：{{ formatDate(task.startTime, 'YYYY-MM-DD') || '未排期' }}</div>
            <div class="detail-row">完成：{{ formatDate(task.endTime, 'YYYY-MM-DD') || '未排期' }}</div>
            <div v-if="task.remark" class="detail-row">备注：{{ task.remark }}</div>
          </div>
        </el-popover>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatDate } from '@/utils/formatTime'
import { computed } from 'vue'
import { TASK_STATUS, type ProjectTaskVO } from '@/api/saas/project'
import { buildTimeline } from './project-utils'

defineOptions({ name: 'ProjectTimeline' })

const props = defineProps<{
  project: {
    startDate?: string
    planEndDate?: string
    progress?: number
  }
  tasks: ProjectTaskVO[]
  userMap?: Record<number, string>
}>()

const statusCfg = (status?: number) => TASK_STATUS[(status ?? 0) as keyof typeof TASK_STATUS]

const ownerName = (ownerId?: number | string) => {
  if (!ownerId) return '未指派'
  return props.userMap?.[Number(ownerId)] || `#${ownerId}`
}

const timeline = computed(() => buildTimeline(props.tasks, props.project.startDate, props.project.planEndDate))

const rangeStart = computed(() => timeline.value.rangeStart)
const rangeEnd = computed(() => timeline.value.rangeEnd)

const rangeText = computed(() => {
  if (!props.project.startDate && !props.project.planEndDate) return ''
  return `${props.project.startDate || '—'} ~ ${props.project.planEndDate || '—'}`
})

/** 今天是否落在项目周期内；在内则返回轨道百分比，否则 null */
const todayPercent = computed(() => {
  if (rangeStart.value === null || rangeEnd.value === null) return null
  const now = Date.now()
  if (now < rangeStart.value || now > rangeEnd.value) return null
  return Math.min(100, Math.max(0, ((now - rangeStart.value) / (rangeEnd.value - rangeStart.value)) * 100))
})

/** 按阶段分组已排期条目 */
const grouped = computed(() => {
  const map = new Map<string, { stageName: string; bars: typeof timeline.value.planned }>()
  for (const bar of timeline.value.planned) {
    const name = bar.task.stageName || '未分组'
    if (!map.has(name)) map.set(name, { stageName: name, bars: [] })
    map.get(name)!.bars.push(bar)
  }
  return [...map.values()]
})

const unplanned = computed(() => timeline.value.unplanned)
</script>

<style lang="scss" scoped>
.timeline-wrap {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.project-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;
}

.project-title {
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.project-range {
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.muted {
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.track {
  position: relative;
  height: 18px;
  border-radius: 9px;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
}

.track-fill {
  height: 100%;
  border-radius: 9px;
  background: var(--symi-brand, var(--color-palette-2157ac));
}

.today-marker {
  position: absolute;
  top: -3px;
  bottom: -3px;
  width: 2px;
  background: var(--color-palette-d97706);
}

.empty {
  display: flex;
  align-items: center;
  justify-content: center;
}

.empty-text {
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.timeline-scroll {
  overflow-x: auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.tl-row {
  display: grid;
  grid-template-columns: 120px minmax(280px, 1fr);
  gap: 12px;
  align-items: center;
  min-width: 420px;
}

.tl-stage {
  font-size: 13px;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.tl-track {
  position: relative;
  min-height: 28px;
  border-radius: 8px;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
}

.tl-bar {
  position: absolute;
  top: 6px;
  height: 14px;
  min-width: 14px;
  border: none;
  border-radius: 7px;
  background: var(--symi-brand, var(--color-palette-2157ac));
  cursor: pointer;
  padding: 0;

  &.is-point {
    width: 14px !important;
    border-radius: 50%;
  }

  &:focus-visible {
    outline: 2px solid var(--symi-brand, var(--color-palette-2157ac));
    outline-offset: 2px;
  }
}

.detail-title {
  font-weight: 600;
  margin-bottom: 8px;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.detail-row {
  font-size: 13px;
  line-height: 1.8;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.unplanned {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.unplanned-title {
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.unplanned-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  min-height: 40px;
  font-size: 13px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  border: none;
  background: none;
  padding: 0;
  cursor: pointer;
  width: fit-content;

  &:focus-visible {
    outline: 2px solid var(--symi-brand, var(--color-palette-2157ac));
    outline-offset: 2px;
  }
}

.up-stage {
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.empty-block {
  padding: 40px 0;
  text-align: center;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

@media (prefers-reduced-motion: reduce) {
  .tl-bar,
  .track-fill {
    transition: none;
  }
}
</style>
