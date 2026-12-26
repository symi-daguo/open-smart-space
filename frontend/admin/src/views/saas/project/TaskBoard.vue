<template>
  <div class="task-board">
    <div v-for="col in BOARD_COLUMNS" :key="col.key" class="board-col">
      <div class="col-head">
        <span class="col-title">{{ col.label }}</span>
        <span class="col-count">{{ counts[col.key as keyof BoardCount] }}</span>
      </div>
      <div
        class="col-body"
        :class="{ 'is-over': hoverCol === col.key }"
        @dragover.prevent="onDragOver(col.key)"
        @drop.prevent="onDrop(col.key, $event)"
        @dragleave="onDragLeave"
      >
        <div
          v-for="task in tasksIn(col.status)"
          :key="task.id"
          class="task-card"
          :class="{ 'is-locked': lockedTaskId === task.id, 'is-dragging': dragId === task.id }"
          draggable="true"
          @dragstart="onDragStart(task, $event)"
          @dragend="onDragEnd"
        >
          <div class="card-main">
            <span class="card-stage">{{ task.stageName }}</span>
            <el-tag size="small" :type="statusCfg(task.status)?.type || 'info'" effect="light">
              {{ statusCfg(task.status)?.label }}
            </el-tag>
          </div>
          <div class="card-action">{{ task.action }}</div>
          <div class="card-meta">
            <span class="meta-item">{{ ownerName(task.ownerId) }}</span>
            <span v-if="task.startTime" class="meta-item tabular-nums">{{ formatDate(task.startTime, 'MM-DD') }}</span>
            <span v-if="task.endTime" class="meta-item tabular-nums">～ {{ formatDate(task.endTime, 'MM-DD') }}</span>
          </div>
          <div class="card-ops">
            <el-dropdown trigger="click" @command="(cmd: string) => onMove(task, Number(cmd))">
              <button class="op-link" type="button" :aria-label="`移动 ${task.stageName} · ${task.action}`">
                移到<Icon icon="ep:arrow-down" class="ml-2px" />
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="target in BOARD_COLUMNS" :key="target.key" :command="target.status">
                    {{ target.label }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
        <el-empty v-if="tasksIn(col.status).length === 0" description="暂无任务" :image-size="48" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { TASK_STATUS, updateTaskStatus, type ProjectTaskVO } from '@/api/saas/project'
import { formatDate } from '@/utils/formatTime'
import { BOARD_COLUMNS, boardColumnOf, countByBoard, moveTaskStatus, type BoardCount } from './project-utils'

defineOptions({ name: 'ProjectTaskBoard' })

const props = defineProps<{
  tasks: ProjectTaskVO[]
  /** 用户 id → 姓名映射，取不到时显示 #ownerId */
  userMap?: Record<number, string>
}>()

const emit = defineEmits<{ change: [] }>()

const message = useMessage()

const localTasks = ref<ProjectTaskVO[]>([...props.tasks])
// 外部刷新（看板状态落库后重拉总览）时同步最新任务，避免本地缓存旧状态
watch(() => props.tasks, (next) => {
  localTasks.value = [...next]
})
const dragId = ref<number | string | null>(null)
const hoverCol = ref<string | null>(null)
const lockedTaskId = ref<number | string | null>(null)

const counts = computed<BoardCount>(() => countByBoard(localTasks.value))

const statusCfg = (status?: number) => TASK_STATUS[(status ?? 0) as keyof typeof TASK_STATUS]

const ownerName = (ownerId?: number | string) => {
  if (!ownerId) return '未指派'
  return props.userMap?.[Number(ownerId)] || `#${ownerId}`
}

const tasksIn = (colStatus: number) =>
  localTasks.value.filter((task) => boardColumnOf(task.status) === colStatus)

// ============ 拖拽 ============

const onDragStart = (task: ProjectTaskVO, e: DragEvent) => {
  if (lockedTaskId.value) return
  dragId.value = task.id
  e.dataTransfer?.setData('text/plain', String(task.id))
  if (e.dataTransfer) e.dataTransfer.effectAllowed = 'move'
}

const onDragOver = (colKey: string) => {
  hoverCol.value = colKey
}

const onDragLeave = () => {
  hoverCol.value = null
}

const onDrop = async (colKey: string, e: DragEvent) => {
  e.preventDefault()
  const raw = e.dataTransfer?.getData('text/plain')
  hoverCol.value = null
  if (!raw) return
  const target = BOARD_COLUMNS.find((c) => c.key === colKey)
  if (!target) return
  await commit(raw, target.status)
}

const onDragEnd = () => {
  dragId.value = null
  hoverCol.value = null
}

// ============ 状态流转（乐观更新 + 失败回滚） ============

const commit = async (taskIdRaw: string | number, targetStatus: number) => {
  const task = localTasks.value.find((t) => String(t.id) === String(taskIdRaw))
  if (!task || lockedTaskId.value) return
  if (Number(task.status) === targetStatus) return

  // 并发锁：同一张卡拖拽/提交期间禁止再次移动，避免两个请求交叉覆盖
  lockedTaskId.value = task.id
  const prev = localTasks.value
  localTasks.value = moveTaskStatus(localTasks.value, task.id, targetStatus)

  try {
    await updateTaskStatus(task.id as number, targetStatus)
    message.success('状态已更新')
    emit('change')
  } catch (err) {
    // 失败回滚：本地状态与计数恢复到提交前，按后端权威结果展示
    localTasks.value = prev
    message.error(err instanceof Error ? err.message : '状态更新失败，已回滚')
  } finally {
    lockedTaskId.value = null
    dragId.value = null
  }
}

const onMove = async (task: ProjectTaskVO, targetStatus: number) => {
  await commit(task.id as number, targetStatus)
}

/** 外部刷新后同步最新任务列表 */
defineExpose({
  sync: (tasks: ProjectTaskVO[]) => {
    localTasks.value = [...tasks]
  }
})
</script>

<style lang="scss" scoped>
.task-board {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;

  /* 窄屏：列保持固定宽度，容器内受控横向滚动，不把看板压成单列 */
  @media (max-width: 1200px) {
    display: flex;
    gap: 12px;
    overflow-x: auto;
    padding-bottom: 4px;

    .board-col {
      flex: 0 0 260px;
      min-width: 260px;
    }
  }
}

.board-col {
  display: flex;
  flex-direction: column;
  min-width: 0;
  border: 1px solid var(--symi-border, #e6dfd3);
  border-radius: var(--symi-radius, 14px);
  background: var(--symi-surface-2, #faf7f1);
  padding: 12px;
}

.col-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  font-weight: 600;
  color: var(--symi-ink, #1f2937);
}

.col-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 22px;
  height: 22px;
  padding: 0 6px;
  border-radius: 11px;
  background: var(--symi-brand, #2157ac);
  color: #fff;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.col-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  min-height: 160px;
  border-radius: 10px;
  transition: background 0.15s ease, box-shadow 0.15s ease;

  &.is-over {
    background: rgba(33, 87, 172, 0.08);
    box-shadow: inset 0 0 0 1px var(--symi-brand, #2157ac);
  }
}

.task-card {
  background: var(--symi-surface, #fffdf9);
  border: 1px solid var(--symi-border, #e6dfd3);
  border-radius: 10px;
  padding: 12px;
  box-shadow: 0 4px 14px rgba(31, 41, 55, 0.06);
  cursor: grab;

  &.is-dragging {
    opacity: 0.55;
  }

  &.is-locked {
    cursor: wait;
    opacity: 0.75;
  }
}

.card-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.card-stage {
  font-weight: 500;
  color: var(--symi-ink, #1f2937);
}

.card-action {
  margin-top: 4px;
  font-size: 13px;
  color: var(--symi-muted, #6b7280);
}

.card-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--symi-muted, #6b7280);
}

.card-ops {
  margin-top: 8px;
}

.op-link {
  display: inline-flex;
  align-items: center;
  min-height: 40px;
  border: none;
  background: none;
  padding: 0 4px;
  color: var(--symi-brand, #2157ac);
  font-size: 12px;
  cursor: pointer;

  &:focus-visible {
    outline: 2px solid var(--symi-brand, #2157ac);
    outline-offset: 2px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .task-card,
  .col-body {
    transition: none;
  }
}
</style>
