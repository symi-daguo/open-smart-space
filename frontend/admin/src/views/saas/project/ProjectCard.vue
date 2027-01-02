<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="project-card" @click="emit('overview', project.id)">
    <ProjectCover
      class="card-cover"
      :name="project.name"
      :project-id="project.id"
      :cover-url="project.coverUrl || undefined"
      variant="card"
      height="120px"
    />
    <div class="card-body">
      <div class="card-title">
        <span class="card-name">{{ project.name }}</span>
        <el-tag :type="PROJECT_STATUS[project.status]?.type || 'info'" effect="light" size="small">
          {{ PROJECT_STATUS[project.status]?.label || '未知' }}
        </el-tag>
      </div>
      <div class="card-sub">
        <span>{{ project.projectNo || '—' }}</span>
        <span v-if="project.customerName"> · {{ project.customerName }}</span>
      </div>
      <div class="card-line">
        <span class="line-label">经理</span>
        <span>{{ managerName }}</span>
      </div>
      <div class="card-line">
        <span class="line-label">交付</span>
        <span class="tabular-nums">{{ project.planEndDate || '未排期' }}</span>
      </div>

      <div class="card-progress">
        <el-progress :percentage="project.progress || 0" :stroke-width="8" :color="progressColor" />
      </div>

      <div class="card-next">
        <Icon icon="ep:alarm-clock" class="next-icon" />
        <span>{{ nextTaskText }}</span>
      </div>

      <div class="card-actions" @click.stop>
        <el-button link type="primary" @click="emit('overview', project.id)">总览</el-button>
        <el-button link type="primary" @click="emit('matrix', project.id)">施工看板</el-button>
        <el-dropdown trigger="click" @command="(cmd: string) => onCommand(cmd)">
          <el-button link type="primary">
            更多<Icon icon="ep:arrow-down" class="ml-2px" />
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-if="project.status === 1" command="status:2" v-hasPermi="['saas:project:update']">
                转为施工中
              </el-dropdown-item>
              <el-dropdown-item v-if="project.status === 2" command="status:3" v-hasPermi="['saas:project:update']">
                标记完成
              </el-dropdown-item>
              <el-dropdown-item v-if="project.status === 1 || project.status === 2" command="status:4" v-hasPermi="['saas:project:update']">
                作废
              </el-dropdown-item>
              <el-dropdown-item command="docs:dispatch">派工单</el-dropdown-item>
              <el-dropdown-item command="docs:acceptance">验收单</el-dropdown-item>
              <el-dropdown-item command="docs:inspection">巡检单</el-dropdown-item>
              <el-dropdown-item v-if="signStatusOf === 1" command="sign" v-hasPermi="['saas:project:sign']">
                签约
              </el-dropdown-item>
              <el-dropdown-item command="edit" v-hasPermi="['saas:project:update']">编辑</el-dropdown-item>
              <el-dropdown-item command="delete" v-hasPermi="['saas:project:delete']">删除</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed } from 'vue'
import { PROJECT_STATUS, type ProjectVO } from '@/api/saas/project'
import { nextTaskLabel } from './project-utils'
import ProjectCover from '@/components/ProjectCover/index.vue'

defineOptions({ name: 'ProjectCard' })

const props = defineProps<{
  project: ProjectVO
  userMap?: Record<number, string>
}>()

const emit = defineEmits<{
  overview: [id: string | number]
  matrix: [id: string | number]
  edit: [row: ProjectVO]
  sign: [row: ProjectVO]
  docs: [type: string, id: string | number]
  status: [row: ProjectVO, status: number]
  delete: [row: ProjectVO]
}>()

const signStatusOf = computed(() => Number(props.project.signStatus ?? 1))
const managerName = computed(() => props.project.managerName || userName(props.project.managerId))
const nextTaskText = computed(() => nextTaskLabel(props.project.nextTask))

const userName = (id?: number | string) => {
  if (!id) return '-'
  return props.userMap?.[Number(id)] || `#${id}`
}

const progressColor = computed(() => {
  const p = props.project.progress || 0
  if (p >= 100) return PALETTE['10b981']
  if (p >= 60) return PALETTE['2157ac']
  if (p > 0) return PALETTE['f59e0b']
  return PALETTE['c9cad6']
})

const onCommand = (cmd: string) => {
  if (cmd.startsWith('status:')) {
    emit('status', props.project, Number(cmd.split(':')[1]))
  } else if (cmd.startsWith('docs:')) {
    emit('docs', cmd.split(':')[1], props.project.id)
  } else if (cmd === 'sign') {
    emit('sign', props.project)
  } else if (cmd === 'edit') {
    emit('edit', props.project)
  } else if (cmd === 'delete') {
    emit('delete', props.project)
  }
}
</script>

<style lang="scss" scoped>
.project-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: var(--symi-radius, 14px);
  background: var(--symi-surface, var(--color-palette-fffdf9));
  overflow: hidden;
  cursor: pointer;
  transition: box-shadow 0.15s ease, transform 0.15s ease;

  &:hover {
    box-shadow: var(--symi-shadow, 0 8px 24px rgba(31, 41, 55, 0.08));
    transform: translateY(-2px);
  }
}

.card-cover {
  overflow: hidden;
}

.card-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 14px;
}

.card-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.card-name {
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-sub {
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.card-line {
  display: flex;
  gap: 8px;
  font-size: 13px;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.line-label {
  width: 36px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.card-next {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.next-icon {
  color: var(--symi-brand, var(--color-palette-2157ac));
}

.card-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 8px;
  margin-top: 4px;
}

@media (prefers-reduced-motion: reduce) {
  .project-card {
    transition: none;
  }
}
</style>
