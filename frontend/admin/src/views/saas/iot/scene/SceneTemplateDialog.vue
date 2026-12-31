<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer
    v-model="visible"
    title="场景模板库"
    size="min(900px, calc(100vw - 24px))"
    :destroy-on-close="true"
    @open="onOpen"
  >
    <div class="stpl">
      <!--
        先选项目再看模板。
        模板里的动作是「客厅的灯」这种选择器，必须知道是哪个项目才能预演出
        「能匹配几台、缺什么」，否则用户点完应用才发现一半是空的。
      -->
      <div class="stpl__bar">
        <span class="stpl__label">应用到项目</span>
        <el-select
          v-model="projectId"
          filterable
          placeholder="先选一个项目"
          class="stpl__project"
          @change="onProjectChange"
        >
          <el-option v-for="p in projects" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
        <span v-if="projectId" class="stpl__hint">切换项目会重新预演</span>
      </div>

      <div class="stpl__body">
        <!-- 左：模板列表 -->
        <div class="stpl__list">
          <button
            v-for="t in templates"
            :key="t.id"
            class="stpl__card"
            :class="{ 'is-active': active?.id === t.id }"
            @click="selectTemplate(t)"
          >
            <div class="stpl__card-head">
              <Icon :icon="t.iconKey || 'ep:set-up'" :size="20" />
              <span class="stpl__card-name">{{ t.name }}</span>
              <el-tag v-if="t.official" size="small" effect="plain" type="info">官方</el-tag>
            </div>
            <p class="stpl__card-desc">{{ t.description }}</p>
            <span class="stpl__card-meta">
              {{ t.category }} · {{ (t.actions || []).length }} 条动作
            </span>
          </button>
        </div>

        <!-- 右：预演 -->
        <div class="stpl__detail">
          <template v-if="!active">
            <div class="stpl__empty">左边选一个模板，这里会告诉你能匹配到哪些设备</div>
          </template>
          <template v-else>
            <div class="stpl__detail-head">
              <Icon :icon="active.iconKey || 'ep:set-up'" :size="16" />
              <span>{{ active.name }}</span>
            </div>

            <div v-if="!projectId" class="stpl__empty">先选项目才能预演</div>
            <div v-else-if="previewLoading" class="stpl__empty">正在核对设备…</div>
            <template v-else-if="preview">
              <!-- 汇总条：一眼看出成不成 -->
              <div class="stpl__summary">
                <span>
                  <b>{{ preview.summary.actionCount }}</b> 条动作可执行
                </span>
                <span v-if="preview.summary.missingCount" class="stpl__summary-bad">
                  <b>{{ preview.summary.missingCount }}</b> 条缺设备
                </span>
                <span v-else class="stpl__summary-ok">设备齐全</span>
              </div>

              <!-- 时间轴：客户看到的就是这个顺序 -->
              <div class="stpl__timeline">
                <div v-for="(m, i) in preview.matched" :key="i" class="stpl__row">
                  <span class="stpl__delay">{{ m.delayMs || 0 }}ms</span>
                  <Icon :icon="iconOf(m.domain)" :size="14" class="stpl__row-icon" />
                  <span class="stpl__row-name">{{ m.name }}</span>
                  <span class="stpl__row-svc">{{ serviceLabel(m.domain, m.service) }}</span>
                </div>
              </div>

              <!-- 缺什么要说人话，别只说「未匹配」 -->
              <div v-if="preview.missing.length" class="stpl__missing">
                <div class="stpl__missing-title">
                  <Icon icon="ep:warning" :size="13" />
                  这些动作找不到设备
                </div>
                <div v-for="(msg, i) in preview.missing" :key="i" class="stpl__missing-item">
                  {{ msg }}
                </div>
                <div class="stpl__missing-tip">
                  先把对应设备绑到该项目（设备管理 › 绑定项目与房间），再回来应用
                </div>
              </div>
            </template>
          </template>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="applying"
        :disabled="!canApply"
        @click="doApply"
      >
        应用并生成场景
      </el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
/**
 * 场景模板库
 *
 * 用户在这里做一件事：从 10 套行业标配场景里挑一个，应用到自己项目。
 * 生成的是**草稿场景**，还要人去确认绑定关系再发布 —— 不让「一键生成」直接把
 * 没核对过的动作发到真机上。
 */
import {
  applySceneTemplate,
  getSceneTemplateList,
  previewSceneTemplate,
  type SceneTemplatePreviewVO,
  type SceneTemplateVO
} from '@/api/saas/iot/sceneTemplate'
import { getProjectPage } from '@/api/saas/project'

defineOptions({ name: 'SceneTemplateDialog' })

const visible = defineModel<boolean>({ default: false })
const emit = defineEmits<{ (e: 'applied', sceneId: string | number): void }>()

const message = useMessage()

const templates = ref<SceneTemplateVO[]>([])
const projects = ref<{ id: number; name: string }[]>([])
const projectId = ref<number>()
const active = ref<SceneTemplateVO>()
const preview = ref<SceneTemplatePreviewVO>()
const previewLoading = ref(false)
const applying = ref(false)

/** 一条都匹配不上时不让点应用 —— 生成了也全是空动作，没意义 */
const canApply = computed(
  () => !!active.value && !!preview.value && preview.value.summary.actionCount > 0
)

const onOpen = async () => {
  if (!templates.value.length) {
    templates.value = (await getSceneTemplateList()) || []
  }
  if (!projects.value.length) {
    const page = await getProjectPage({ pageNo: 1, pageSize: 200 })
    projects.value = (page?.list || []).map((p: any) => ({ id: p.id, name: p.name }))
  }
}

const selectTemplate = async (t: SceneTemplateVO) => {
  active.value = t
  preview.value = undefined
  await runPreview()
}

const onProjectChange = async () => {
  preview.value = undefined
  await runPreview()
}

const runPreview = async () => {
  if (!active.value || !projectId.value) {
    return
  }
  previewLoading.value = true
  try {
    preview.value = (await previewSceneTemplate(active.value.id, projectId.value)) as any
  } catch (e: any) {
    message.error(e?.message || '预演失败')
  } finally {
    previewLoading.value = false
  }
}

const doApply = async () => {
  if (!active.value || !projectId.value) {
    return
  }
  applying.value = true
  try {
    const sceneId = await applySceneTemplate(active.value.id, projectId.value)
    message.success('已生成草稿场景，确认绑定关系后再发布')
    visible.value = false
    emit('applied', sceneId)
  } catch (e: any) {
    message.error(e?.message || '应用失败')
  } finally {
    applying.value = false
  }
}

/** 品类 → 图标（iconify，不用 emoji） */
const iconOf = (domain: string) => {
  const map: Record<string, string> = {
    light: 'mdi:lightbulb-outline',
    cover: 'mdi:curtains',
    climate: 'mdi:air-conditioner',
    switch: 'mdi:light-switch',
    'alarm_control_panel': 'mdi:shield-home-outline',
    sensor: 'mdi:thermometer'
  }
  return map[domain] || 'mdi:chip'
}

/** 服务名 → 人话 */
const serviceLabel = (domain: string, service: string) => {
  const map: Record<string, string> = {
    turn_on: domain === 'climate' ? '开启' : '打开',
    turn_off: domain === 'climate' ? '关闭' : '关闭',
    open_cover: '打开',
    close_cover: '合上',
    set_cover_position: '调到指定位置',
    alarm_arm_away: '布防'
  }
  return map[service] || service
}

watch(visible, (v) => {
  if (!v) {
    active.value = undefined
    preview.value = undefined
  }
})
</script>

<style lang="scss" scoped>
.stpl {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.stpl__bar {
  display: flex;
  gap: 10px;
  align-items: center;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.stpl__label {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.stpl__project {
  width: 260px;
}

.stpl__hint {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.stpl__body {
  display: flex;
  flex: 1;
  gap: 16px;
  min-height: 0;
}

/* 左：模板卡片列表 */
.stpl__list {
  display: flex;
  flex: 1 1 46%;
  flex-direction: column;
  gap: 8px;
  overflow-y: auto;
}

.stpl__card {
  padding: 10px 12px;
  text-align: left;
  cursor: pointer;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition: border-color 0.15s, background-color 0.15s;

  &:hover {
    border-color: var(--el-border-color);
  }

  &.is-active {
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary);
  }
}

.stpl__card-head {
  display: flex;
  gap: 8px;
  align-items: center;
}

.stpl__card-name {
  flex: 1;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.stpl__card-desc {
  margin: 4px 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
  overflow-wrap: anywhere;
}

.stpl__card-meta {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

/* 右：预演详情 */
.stpl__detail {
  flex: 1 1 54%;
  padding-left: 16px;
  overflow-y: auto;
  border-left: 1px solid var(--el-border-color-lighter);
}

.stpl__detail-head {
  display: flex;
  gap: 6px;
  align-items: center;
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.stpl__empty {
  padding: 30px 0;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  text-align: center;
}

.stpl__summary {
  display: flex;
  gap: 14px;
  padding: 8px 10px;
  margin-bottom: 10px;
  font-size: 12px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}

.stpl__summary-ok {
  color: var(--el-color-success);
}

.stpl__summary-bad {
  color: var(--el-color-warning);
}

.stpl__timeline {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.stpl__row {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 6px 8px;
  font-size: 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.stpl__delay {
  min-width: 52px;
  font-family: var(--el-font-family-mono, monospace);
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.stpl__row-icon {
  color: var(--el-color-primary);
}

.stpl__row-name {
  flex: 1;
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.stpl__row-svc {
  color: var(--el-text-color-secondary);
}

.stpl__missing {
  padding: 10px;
  margin-top: 12px;
  background: var(--el-color-warning-light-9);
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: 6px;
}

.stpl__missing-title {
  display: flex;
  gap: 6px;
  align-items: center;
  margin-bottom: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.stpl__missing-item {
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}

.stpl__missing-tip {
  margin-top: 6px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}
</style>
