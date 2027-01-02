<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="scene-panel">
    <div class="section-title">场景列表</div>
    <div v-if="!scenes.length" class="bind-hint">当前包暂无场景定义。</div>

    <div class="scene-list" data-testid="space3d-scene-list">
      <div
        v-for="scene in scenes"
        :key="scene.sceneKey"
        class="scene-item"
        :class="{ active: selectedSceneKey === scene.sceneKey }"
        data-testid="space3d-scene-item"
        @click="selectScene(scene)"
      >
        <div class="scene-main">
          <span class="scene-name">{{ scene.name || scene.sceneKey }}</span>
          <el-tag size="small" :type="scene.binding ? 'success' : 'info'" effect="light">
            {{ scene.binding ? '已绑定' : '未绑定' }}
          </el-tag>
        </div>
        <div class="scene-sub">
          动作 {{ scene.actionCount ?? scene.actions?.length ?? 0 }} 条
          <template v-if="scene.unmapped?.length"> · 未绑定对象 {{ scene.unmapped.length }}</template>
        </div>
      </div>
    </div>

    <div v-if="currentScene" class="scene-detail">
      <div class="meta-row">
        <span class="meta-key">场景键</span>
        <span class="meta-val">{{ currentScene.sceneKey }}</span>
      </div>
      <el-form label-width="92px" class="scene-form">
        <el-form-item label="原生场景实体">
          <el-input
            v-model="nativeEntityId"
            placeholder="scene. 开头的原生场景实体 ID，可留空走派生通道"
            clearable
            data-testid="space3d-scene-native-input"
          />
        </el-form-item>
        <el-form-item label="执行实例">
          <el-select v-model="selectedInstanceId" placeholder="默认使用包绑定实例" clearable class="!w-200px">
            <el-option v-for="ins in instanceOptions" :key="ins.id" :label="ins.name" :value="ins.id" />
          </el-select>
        </el-form-item>
      </el-form>

      <div class="scene-actions">
        <el-button
          size="small"
          type="primary"
          plain
          :loading="bindingScene"
          :disabled="!currentScene"
          data-testid="space3d-scene-bind"
          v-hasPermi="['saas:iot:space3d:scene']"
          @click="handleBindScene"
        >
          绑定场景
        </el-button>
        <el-button
          size="small"
          type="primary"
          :loading="activating"
          :disabled="!currentScene"
          data-testid="space3d-scene-activate"
          v-hasPermi="['saas:iot:space3d:scene']"
          @click="handleActivate"
        >
          激活场景
        </el-button>
      </div>

      <div v-if="activateResult" class="activate-result">
        <div class="result-head">
          <span>通道：{{ activateResult.channel === 'native' ? '原生' : '派生' }}</span>
          <span>成功 {{ activateResult.successActions ?? 0 }}</span>
          <span>失败 {{ activateResult.failedActions ?? 0 }}</span>
          <span>合计 {{ activateResult.totalActions ?? 0 }}</span>
        </div>
        <div v-if="activateResult.unmapped?.length" class="result-unmapped">
          未绑定对象：{{ activateResult.unmapped.map((u) => u.name || u.objectId).join('、') }}
        </div>
        <div v-if="activateResult.results?.length" class="result-rows">
          <div v-for="(r, idx) in activateResult.results" :key="idx" class="result-row">
            <el-tag size="small" :type="r.success ? 'success' : 'danger'">{{ r.success ? '成功' : '失败' }}</el-tag>
            <span class="result-entity">{{ r.entityId || r.objectId || '—' }}</span>
            <span v-if="r.service" class="result-service">{{ r.service }}</span>
            <span v-if="r.error" class="result-error">{{ r.error }}</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  activateSpace3dScene,
  saveSpace3dSceneBinding,
  type Space3dActivateResult,
  type Space3dScene
} from '@/api/saas/iot/space3d'

const props = defineProps<{
  packageId: number
  scenes: Space3dScene[]
  instanceOptions: { id: number; name: string }[]
}>()

const emit = defineEmits<{ (e: 'reload'): void }>()

const message = useMessage()

const selectedSceneKey = ref<string>('')
const nativeEntityId = ref('')
const selectedInstanceId = ref<number | undefined>(undefined)
const bindingScene = ref(false)
const activating = ref(false)
const activateResult = ref<Space3dActivateResult | null>(null)

const currentScene = computed(() => props.scenes.find((s) => s.sceneKey === selectedSceneKey.value) || null)

watch(
  () => props.scenes,
  () => {
    if (!props.scenes.find((s) => s.sceneKey === selectedSceneKey.value)) {
      selectedSceneKey.value = ''
      nativeEntityId.value = ''
      activateResult.value = null
    }
  }
)

const selectScene = (scene: Space3dScene) => {
  selectedSceneKey.value = scene.sceneKey
  nativeEntityId.value = scene.binding?.nativeEntityId || scene.nativeTarget || ''
  activateResult.value = null
}

const handleBindScene = async () => {
  if (!currentScene.value) return
  bindingScene.value = true
  try {
    await saveSpace3dSceneBinding({
      packageId: props.packageId,
      sceneKey: currentScene.value.sceneKey,
      nativeEntityId: nativeEntityId.value || undefined,
      expectedRevision: currentScene.value.binding?.revision
    })
    message.success('场景绑定已保存')
    emit('reload')
  } catch (err: any) {
    if (err?.code === 409) message.warning(err.message || '版本冲突，请刷新后重试')
  } finally {
    bindingScene.value = false
  }
}

const handleActivate = async () => {
  if (!currentScene.value) return
  activating.value = true
  activateResult.value = null
  try {
    const res: any = await activateSpace3dScene({
      packageId: props.packageId,
      sceneKey: currentScene.value.sceneKey,
      instanceId: selectedInstanceId.value,
      dryRun: false
    })
    activateResult.value = res
    const failed = res?.failedActions ?? 0
    if (failed > 0) message.warning(`场景已执行：${res?.successActions ?? 0} 条成功，${failed} 条失败`)
    else message.success(`场景已执行：${res?.successActions ?? 0} 条成功`)
    emit('reload')
  } catch (err: any) {
    message.error(err?.message || '场景激活失败')
  } finally {
    activating.value = false
  }
}
</script>

<style lang="scss" scoped>
.scene-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.section-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.bind-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.6;
}

.scene-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 300px;
  overflow: auto;
}

.scene-item {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  padding: 8px 10px;
  cursor: pointer;

  &.active {
    border-color: var(--el-color-primary, var(--color-palette-1d6ce0));
    background: rgba(29, 108, 224, 0.06);
  }
}

.scene-main {
  display: flex;
  align-items: center;
  gap: 8px;
}

.scene-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.scene-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 3px;
}

.scene-detail {
  border-top: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  padding-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.meta-row {
  display: flex;
  gap: 10px;
  font-size: 12px;
}

.meta-key {
  width: 64px;
  flex-shrink: 0;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.meta-val {
  color: var(--text-primary, var(--color-palette-17407f));
  word-break: break-all;
}

.scene-form {
  :deep(.el-form-item) {
    margin-bottom: 10px;
  }
}

.scene-actions {
  display: flex;
  gap: 8px;
}

.activate-result {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.result-head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12px;
  color: var(--text-primary, var(--color-palette-17407f));
}

.result-unmapped {
  font-size: 12px;
  color: var(--color-palette-b8860b);
}

.result-rows {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 180px;
  overflow: auto;
}

.result-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}

.result-entity {
  color: var(--text-primary, var(--color-palette-17407f));
}

.result-service {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.result-error {
  color: var(--color-palette-f56c6c);
}
</style>
