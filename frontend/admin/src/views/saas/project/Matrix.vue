<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    width="min(1000px, calc(100vw - 16px))"
    top="6vh"
    :close-on-click-modal="false"
    append-to-body
    class="matrix-dialog"
    destroy-on-close
  >
    <template #header>
      <div class="matrix-header">
        <div class="header-main">
          <div class="project-name">{{ matrix.projectName || '施工看板' }}</div>
          <div class="header-sub">
            8 个施工节点 × {{ matrix.actions.length || 5 }} 个标准操作 · 共
            {{ matrix.totalCount }} 项任务，已完成 {{ matrix.finishedCount }} 项
          </div>
          <div class="header-context">
            <span v-if="projectInfo.managerName">经理：{{ projectInfo.managerName }}</span>
            <span>计划交付：{{ projectInfo.planEndDate || '未排期' }}</span>
            <span>下一项：{{ nextTaskText }}</span>
          </div>
        </div>
        <div class="header-progress">
          <el-progress
            type="circle"
            :percentage="matrix.progress"
            :width="72"
            :stroke-width="7"
            :color="progressColor"
          />
        </div>
      </div>
    </template>

    <div v-loading="loading" class="matrix-body">
      <!-- 图例：让「哪格没干」不靠猜 -->
      <div class="legend">
        <span class="legend-title">图例</span>
        <span v-for="(v, k) in TASK_STATUS" :key="k" class="legend-item">
          <i class="dot" :style="{ background: v.color }"></i>{{ v.label }}
        </span>
        <span class="legend-tip">点击格子可修改状态</span>
      </div>

      <div
        class="matrix-grid"
        :style="{ gridTemplateColumns: `136px repeat(${matrix.actions.length || 5}, minmax(96px, 1fr))` }"
      >
        <div class="grid-corner">施工阶段 \ 操作</div>
        <div v-for="action in matrix.actions" :key="'head-' + action" class="grid-head">
          {{ action }}
        </div>

        <template v-for="stage in matrix.stages" :key="stage.stageName">
          <div class="grid-stage">
            <span class="stage-index">{{ stage.stageSort }}</span>
            <span class="stage-name">{{ stage.stageName }}</span>
          </div>
          <button
            v-for="task in stage.tasks"
            :key="stage.stageName + '-' + task.action"
            class="cell"
            :class="{ 'is-empty': !task.id }"
            :style="cellStyle(task)"
            :disabled="!task.id"
            :title="cellTitle(stage, task)"
            @click="openStatusDialog(stage.stageName, task)"
          >
            {{ statusCfg(task.status)?.label }}
          </button>
        </template>
      </div>

      <el-empty v-if="!loading && matrix.stages.length === 0" description="该项目还没有施工任务" />
    </div>

    <!-- 改状态：先确认再写库，避免手滑点错一格 -->
    <el-dialog
      v-model="statusVisible"
      title="修改施工状态"
      width="min(440px, calc(100vw - 32px))"
      append-to-body
      :close-on-click-modal="false"
    >
      <div class="status-target">{{ statusTarget }}</div>
      <el-radio-group v-model="targetStatus" class="status-group">
        <el-radio-button v-for="(v, k) in TASK_STATUS" :key="k" :value="Number(k)">
          {{ v.label }}
        </el-radio-button>
      </el-radio-group>
      <div class="status-tip">
        改成「进行中」会自动记录开始时间，改成「已完成」及以后会记录完成时间。
      </div>
      <template #footer>
        <el-button @click="statusVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitStatus">确定</el-button>
      </template>
    </el-dialog>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button :loading="loading" @click="loadMatrix">刷新</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { ref, computed } from 'vue'
import { TASK_STATUS, getTaskMatrix, getProject, updateTaskStatus, type ProjectTaskVO, type TaskMatrix, type ProjectVO } from '@/api/saas/project'
import { nextTaskLabel } from './project-utils'

defineOptions({ name: 'ProjectMatrix' })

const emit = defineEmits(['change'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const submitting = ref(false)
const projectId = ref<number | string>()
const projectInfo = ref<ProjectVO>({})

const matrix = ref<TaskMatrix>({
  projectId: 0,
  projectName: '',
  totalCount: 0,
  finishedCount: 0,
  progress: 0,
  actions: [],
  stages: []
})

const nextTaskText = computed(() => nextTaskLabel(projectInfo.value.nextTask))

const statusVisible = ref(false)
const statusTarget = ref('')
const targetStatus = ref(0)
const currentTaskId = ref<number>()

const progressColor = computed(() => {
  const p = matrix.value.progress
  if (p >= 100) return PALETTE['10b981']
  if (p >= 60) return PALETTE['2157ac']
  if (p > 0) return PALETTE['f59e0b']
  return PALETTE['c9cad6']
})

/** 状态配置查询：模板里不能直接 TASK_STATUS[number]，TS 会报没有数字索引签名 */
const statusCfg = (status?: number) => TASK_STATUS[(status ?? 0) as keyof typeof TASK_STATUS]

const cellStyle = (task: ProjectTaskVO) => {
  const cfg = statusCfg(task.status)
  return {
    background: cfg?.color || PALETTE['c9cad6'],
    color: cfg?.text || PALETTE['5c5d6e']
  }
}

const cellTitle = (stage: any, task: ProjectTaskVO) => {
  return `${stage.stageName} · ${task.action}：${statusCfg(task.status)?.label || '未知'}`
}

const loadMatrix = async () => {
  if (!projectId.value) return
  loading.value = true
  try {
    matrix.value = await getTaskMatrix(projectId.value)
    // 头部项目上下文：经理 / 计划交付日 / 下一项待办，取自项目详情（后端已回填）
    projectInfo.value = (await getProject(projectId.value)) || {}
  } finally {
    loading.value = false
  }
}

/** 打开看板 */
const open = async (id: number | string) => {
  projectId.value = id
  visible.value = true
  await loadMatrix()
}
defineExpose({ open })

const openStatusDialog = (stageName: string, task: ProjectTaskVO) => {
  if (!task.id) return
  currentTaskId.value = task.id
  statusTarget.value = `${stageName} · ${task.action}`
  targetStatus.value = task.status || 0
  statusVisible.value = true
}

const submitStatus = async () => {
  const taskId = currentTaskId.value
  if (!taskId) return
  submitting.value = true
  try {
    await updateTaskStatus(taskId, targetStatus.value)
    message.success('状态已更新')
    statusVisible.value = false
    await loadMatrix()
    emit('change')
  } finally {
    submitting.value = false
  }
}
</script>

<style lang="scss" scoped>
.matrix-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-right: 24px;
}

.project-name {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.header-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.header-context {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.matrix-body {
  min-height: 200px;
  overflow-x: auto;
}

.legend {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 16px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.legend-title {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 4px;
}

.legend-tip {
  margin-left: auto;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* 8 行 × N 列的矩阵：用 CSS Grid，不引第三方的表，省一层依赖 */
.matrix-grid {
  display: grid;
  gap: 8px;
  min-width: max-content;
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 8px;
  background: var(--bg-page, var(--color-palette-fafbfd));
}

.grid-corner,
.grid-head {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 38px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  background: var(--surface-card);
  border-radius: 8px;
}

.grid-stage {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 38px;
  padding: 0 12px;
  background: var(--surface-card);
  border-radius: 8px;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.stage-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--color-palette-eef0f7);
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  flex-shrink: 0;
}

.stage-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cell {
  height: 40px;
  border: none;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;

  &:hover:not(:disabled) {
    transform: translateY(-1px);
    box-shadow: 0 3px 10px rgba(28, 27, 46, 0.16);
  }

  &.is-empty {
    background: var(--surface-subtle) !important;
    color: var(--color-palette-b9bac8) !important;
    cursor: not-allowed;
  }
}

.status-target {
  margin-bottom: 16px;
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.status-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.status-tip {
  margin-top: 16px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 70vh;
  overflow-y: auto;
}
</style>
