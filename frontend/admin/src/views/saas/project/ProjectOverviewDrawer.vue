<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer
    v-model="visible"
    :title="overview?.project?.name || '项目总览'"
    size="min(720px, calc(100vw - 16px))"
    append-to-body
    destroy-on-close
  >
    <div v-loading="loading" class="overview-body">
      <el-empty v-if="!loading && error" description="项目总览加载失败">
        <el-button type="primary" plain @click="load">重试</el-button>
      </el-empty>

      <el-empty v-else-if="!loading && !overview" description="项目不存在或无权查看" />

      <template v-else-if="overview">
        <!-- Hero -->
        <div class="hero">
          <ProjectCover
            class="hero-cover"
            :name="overview.project.name"
            :project-id="overview.project.id"
            :cover-url="overview.project.coverUrl || undefined"
            variant="hero"
            height="140px"
          />
          <div class="hero-main">
            <div class="hero-title">
              <span class="hero-name">{{ overview.project.name }}</span>
              <el-tag :type="PROJECT_STATUS[overview.project.status]?.type || 'info'" effect="light" round>
                {{ PROJECT_STATUS[overview.project.status]?.label || '未知' }}
              </el-tag>
            </div>
            <div class="hero-sub">
              <span>{{ overview.project.projectNo || '—' }}</span>
              <span v-if="overview.project.customerName"> · {{ overview.project.customerName }}</span>
              <span v-if="managerName"> · 经理：{{ managerName }}</span>
            </div>
            <div class="hero-dates tabular-nums">
              <span v-if="overview.project.startDate || overview.project.planEndDate">
                {{ overview.project.startDate || '—' }} ~ {{ overview.project.planEndDate || '—' }}
              </span>
              <span v-else class="muted">未排期</span>
              <span v-if="overview.project.address" class="hero-address"> · {{ overview.project.address }}</span>
            </div>

            <div class="hero-actions">
              <el-button v-hasPermi="['saas:project:query']" plain @click="emit('openMatrix', overview.project.id)">
                <Icon icon="ep:grid" class="mr-5px" />施工看板
              </el-button>
              <el-button v-hasPermi="['saas:project:dispatch:query']" plain @click="goDocs('dispatch')">派工</el-button>
              <el-button v-hasPermi="['saas:project:acceptance:query']" plain @click="goDocs('acceptance')">验收</el-button>
              <el-button v-hasPermi="['saas:project:acceptance:query']" plain @click="goDocs('delivery')">交付清单</el-button>
              <el-button
                v-if="signStatusOf === 1"
                v-hasPermi="['saas:project:sign']"
                type="primary"
                plain
                @click="emit('sign', overview.project)"
              >
                签约
              </el-button>
              <el-button
                v-hasPermi="['saas:project:update']"
                plain
                @click="emit('edit', overview.project)"
              >
                <Icon icon="ep:edit" class="mr-5px" />编辑
              </el-button>
            </div>
          </div>
          <div class="hero-progress">
            <el-progress
              type="circle"
              :percentage="overview.project.progress || 0"
              :width="76"
              :stroke-width="7"
              :color="progressColor"
            />
            <div class="progress-label">施工进度</div>
          </div>
        </div>

        <!-- 页签 -->
        <el-tabs v-model="activeTab" class="overview-tabs">
          <el-tab-pane label="阶段摘要" name="summary">
            <div class="stage-grid">
              <button
                v-for="stage in overview.stageSummary"
                :key="stage.stageName"
                type="button"
                class="stage-card"
                @click="activeTab = 'board'"
              >
                <div class="stage-head">
                  <span class="stage-name">{{ stage.stageName }}</span>
                  <span class="stage-count tabular-nums">{{ stage.finishedCount }}/{{ stage.totalCount }}</span>
                </div>
                <div class="stage-bars">
                  <span class="seg done" :style="{ width: pct(stage.finishedCount, stage.totalCount) }" />
                  <span class="seg doing" :style="{ width: pct(stage.inProgressCount, stage.totalCount) }" />
                </div>
                <div class="stage-next">
                  待办：{{ stage.nextTask ? `${stage.nextTask.stageName} · ${stage.nextTask.action}` : '暂无待办' }}
                </div>
                <div class="stage-sub">
                  已完成 {{ stage.finishedCount }} · 进行中 {{ stage.inProgressCount }} · 待开始 {{ stage.pendingCount }}
                </div>
              </button>
            </div>
          </el-tab-pane>

          <el-tab-pane label="任务看板" name="board">
            <TaskBoard ref="boardRef" :tasks="overview.tasks" :user-map="userMap" @change="onBoardChange" />
          </el-tab-pane>

          <el-tab-pane label="交付时间轴" name="timeline">
            <ProjectTimeline :project="overview.project" :tasks="overview.tasks" :user-map="userMap" />
          </el-tab-pane>
        </el-tabs>

        <!-- 下一项待办 -->
        <div class="next-task">
          <span class="next-label">下一项待办</span>
          <span class="next-text">{{ nextTaskText }}</span>
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import {
  PROJECT_STATUS,
  getProjectOverview,
  type ProjectOverviewVO
} from '@/api/saas/project'
import { nextTaskLabel } from './project-utils'
import TaskBoard from './TaskBoard.vue'
import ProjectTimeline from './ProjectTimeline.vue'
import ProjectCover from '@/components/ProjectCover/index.vue'

defineOptions({ name: 'ProjectOverviewDrawer' })

const emit = defineEmits<{
  openMatrix: [id: string | number]
  edit: [row: any]
  sign: [row: any]
  refresh: []
}>()

const router = useRouter()
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const error = ref(false)
const overview = ref<ProjectOverviewVO | null>(null)
const boardRef = ref<InstanceType<typeof TaskBoard>>()
const activeTab = ref<'summary' | 'board' | 'timeline'>('summary')

defineProps<{
  /** 用户 id → 姓名映射 */
  userMap?: Record<number, string>
}>()

const managerName = computed(() => overview.value?.project?.managerName || '')
const signStatusOf = computed(() => Number(overview.value?.project?.signStatus ?? 1))
const nextTaskText = computed(() => nextTaskLabel(overview.value?.nextTask))

const progressColor = computed(() => {
  const p = overview.value?.project?.progress || 0
  if (p >= 100) return PALETTE['10b981']
  if (p >= 60) return PALETTE['2157ac']
  if (p > 0) return PALETTE['f59e0b']
  return PALETTE['c9cad6']
})

const pct = (part: number, total: number) => `${total > 0 ? Math.min(100, Math.round((part / total) * 100)) : 0}%`

const goDocs = (type: string) => {
  if (!overview.value) return
  router.push({ path: `/project/${type}`, query: { projectId: String(overview.value.project.id) } })
}

const onBoardChange = async () => {
  emit('refresh')
  // 看板状态已由后端落库，重新拉总览保持任务与阶段摘要一致
  await load()
}

const load = async () => {
  if (!currentId.value) return
  loading.value = true
  error.value = false
  try {
    overview.value = await getProjectOverview(currentId.value)
  } catch (e) {
    error.value = true
    overview.value = null
    message.error(e instanceof Error ? e.message : '项目总览加载失败')
  } finally {
    loading.value = false
  }
}

const currentId = ref<string | number | null>(null)

const open = async (id: string | number, initialTab: 'summary' | 'board' | 'timeline' = 'summary') => {
  currentId.value = id
  visible.value = true
  activeTab.value = initialTab
  await load()
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.overview-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.hero {
  display: grid;
  grid-template-columns: 140px minmax(0, 1fr) 96px;
  gap: 16px;
  align-items: center;
  padding: 16px;
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: var(--symi-radius, 14px);
  background: var(--symi-surface, var(--color-palette-fffdf9));

  @media (max-width: 640px) {
    grid-template-columns: 1fr;
    gap: 12px;

    .hero-progress {
      flex-direction: row;
      justify-content: flex-start;
    }
  }
}

.hero-cover {
  border-radius: 10px;
  overflow: hidden;

  @media (max-width: 640px) {
    width: 100%;
  }
}

.hero-title {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.hero-name {
  font-size: 18px;
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.hero-sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.hero-dates {
  margin-top: 6px;
  font-size: 13px;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.muted {
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.hero-progress {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.progress-label {
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.stage-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;

  @media (max-width: 640px) {
    grid-template-columns: 1fr;
  }
}

.stage-card {
  text-align: left;
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: 12px;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  padding: 14px;
  cursor: pointer;

  &:hover {
    box-shadow: var(--symi-shadow, 0 8px 24px rgba(31, 41, 55, 0.08));
  }

  &:focus-visible {
    outline: 2px solid var(--symi-brand, var(--color-palette-2157ac));
    outline-offset: 2px;
  }
}

.stage-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.stage-name {
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.stage-count {
  font-size: 13px;
  color: var(--symi-brand, var(--color-palette-2157ac));
}

.stage-bars {
  display: flex;
  gap: 4px;
  height: 8px;
  margin: 10px 0;
  border-radius: 4px;
  background: var(--symi-surface, var(--color-palette-fffdf9));
  overflow: hidden;
}

.seg {
  display: block;
  height: 100%;

  &.done {
    background: var(--color-palette-10b981);
  }

  &.doing {
    background: var(--color-palette-f59e0b);
  }
}

.stage-next {
  font-size: 13px;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.stage-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.next-task {
  display: flex;
  gap: 10px;
  padding: 12px 16px;
  border: 1px dashed var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: 12px;
  font-size: 13px;
}

.next-label {
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.next-text {
  color: var(--symi-muted, var(--color-palette-6b7280));
}
</style>
