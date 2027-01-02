<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-if="object" class="selected-panel" data-testid="space3d-selected">
    <div class="selected-head">
      <div class="selected-title">{{ object.name }}</div>
      <el-tag :type="object.binding?.bindStatus ? 'success' : 'info'" size="small" effect="light">
        {{ object.binding?.bindStatus ? `已绑 ${object.binding.entityId || ''}` : '未绑定' }}
      </el-tag>
    </div>

    <div class="selected-meta">
      <div class="meta-row"><span class="meta-key">对象 ID</span><span class="meta-val">{{ object.objectId }}</span></div>
      <div class="meta-row"><span class="meta-key">设备标识</span><span class="meta-val">{{ object.deviceUid || '—' }}</span></div>
      <div class="meta-row">
        <span class="meta-key">房间 / 分区</span>
        <span class="meta-val">{{ object.room || '—' }}<template v-if="object.zoneName"> / {{ object.zoneName }}</template></span>
      </div>
      <div class="meta-row">
        <span class="meta-key">类型</span>
        <span class="meta-val">
          {{ object.objectType === 'virtual_light_group' ? '虚拟灯组' : '物理设备' }}
          <el-tag v-if="object.assetRef" size="small" type="plain" class="ml-4px">模型</el-tag>
          <el-tag v-else size="small" type="info" class="ml-4px">标记</el-tag>
        </span>
      </div>
      <div class="meta-row">
        <span class="meta-key">能力</span>
        <span class="meta-val">{{ (object.capabilities || []).join('、') || '—' }}</span>
      </div>
    </div>

    <!-- ===== 位置 / 变换 ===== -->
    <div class="panel-section">
      <div class="section-title">位置与变换</div>
      <el-form label-width="64px" class="transform-form">
        <el-form-item label="位置 X">
          <el-input-number v-model="form.x" :min="-10000" :max="10000" :step="0.01" controls-position="right" data-testid="space3d-transform-x" />
        </el-form-item>
        <el-form-item label="位置 Y">
          <el-input-number v-model="form.y" :min="-10000" :max="10000" :step="0.01" controls-position="right" data-testid="space3d-transform-y" />
        </el-form-item>
        <el-form-item label="位置 Z">
          <el-input-number v-model="form.z" :min="-10000" :max="10000" :step="0.01" controls-position="right" data-testid="space3d-transform-z" />
        </el-form-item>
        <el-form-item label="旋转 Y">
          <el-input-number v-model="form.rotY" :min="-360" :max="360" :step="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="缩放">
          <el-input-number v-model="form.scale" :min="0.001" :max="1000" :step="0.05" controls-position="right" />
        </el-form-item>
      </el-form>
      <el-button
        type="primary"
        plain
        :loading="savingTransform"
        :disabled="!object"
        data-testid="space3d-save-transform"
        v-hasPermi="['saas:iot:space3d:transform']"
        @click="handleSaveTransform"
      >
        保存变换
      </el-button>
    </div>

    <!-- ===== 绑定 ===== -->
    <div class="panel-section">
      <div class="section-title">设备绑定</div>
      <div v-if="!object.binding" class="bind-hint">当前对象未绑定设备。可先由系统按能力、域名、名称给出候选，再确认绑定。</div>
      <div v-else class="bind-current">
        <div class="meta-row"><span class="meta-key">实体</span><span class="meta-val">{{ object.binding.entityId }}</span></div>
        <div class="meta-row"><span class="meta-key">名称</span><span class="meta-val">{{ object.binding.friendlyName || '—' }}</span></div>
        <div class="meta-row"><span class="meta-key">来源</span><span class="meta-val">{{ object.binding.source === 'auto' ? '自动匹配' : '手动绑定' }}</span></div>
      </div>

      <el-button
        size="small"
        :loading="proposing"
        :disabled="!object"
        data-testid="space3d-propose-bind"
        v-hasPermi="['saas:iot:space3d:binding']"
        @click="handlePropose"
      >
        生成绑定提案
      </el-button>

      <div v-if="proposals.length" class="candidate-list">
        <div
          v-for="(c, idx) in proposals"
          :key="idx"
          class="candidate"
          :class="{ active: selectedCandidate === c }"
          data-testid="space3d-bind-candidate"
          @click="selectedCandidate = c"
        >
          <div class="candidate-main">
            <span class="candidate-name">{{ c.friendlyName || c.entityId || '未命名设备' }}</span>
            <el-tag size="small" :type="c.domain === 'light' ? 'success' : 'plain'">{{ c.domain || '—' }}</el-tag>
          </div>
          <div class="candidate-sub">
            {{ c.entityId }} · {{ c.roomName || '未分区' }}
            <span v-if="c.confidence != null"> · 置信度 {{ Math.round((c.confidence || 0) * 100) }}%</span>
          </div>
          <div v-if="c.gaps?.length" class="candidate-gaps">
            <span v-for="(g, gi) in c.gaps" :key="gi" class="gap">{{ g }}</span>
          </div>
        </div>
        <div v-if="!proposals.length" class="bind-hint">暂无匹配候选，可在设备列表确认后再绑定。</div>
      </div>

      <div class="bind-actions">
        <el-button
          size="small"
          type="primary"
          :disabled="!selectedCandidate"
          :loading="savingBinding"
          data-testid="space3d-bind-save"
          v-hasPermi="['saas:iot:space3d:binding']"
          @click="handleSaveBinding"
        >
          保存绑定
        </el-button>
        <el-button
          size="small"
          type="danger"
          plain
          :disabled="!object.binding"
          :loading="unbinding"
          data-testid="space3d-unbind"
          v-hasPermi="['saas:iot:space3d:binding']"
          @click="handleUnbind"
        >
          解绑
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import {
  proposeSpace3dBindings,
  saveSpace3dBinding,
  saveSpace3dTransform,
  type Space3dCandidate,
  type Space3dObject
} from '@/api/saas/iot/space3d'

const props = defineProps<{
  packageId: number
  object: Space3dObject | null
}>()

const emit = defineEmits<{ (e: 'reload'): void }>()

const message = useMessage()

const form = reactive({ x: 0, y: 0, z: 0, rotY: 0, scale: 1 })
const proposals = ref<Space3dCandidate[]>([])
const selectedCandidate = ref<Space3dCandidate | null>(null)
const proposing = ref(false)
const savingTransform = ref(false)
const savingBinding = ref(false)
const unbinding = ref(false)

watch(
  () => props.object,
  (obj) => {
    proposals.value = []
    selectedCandidate.value = null
    if (!obj) return
    const t = obj.transform || {}
    // 以嵌套 anchor 为准；兼容扁平 anchorX/anchorY/anchorZ 旧字段
    const anchor = t.anchor || {
      x: (t as any).anchorX ?? 0,
      y: (t as any).anchorY ?? 0,
      z: (t as any).anchorZ ?? 0
    }
    form.x = Number(anchor.x) || 0
    form.y = Number(anchor.y) || 0
    form.z = Number(anchor.z) || 0
    form.rotY = Number(t.rotY ?? t.rotYDeg ?? 0) || 0
    form.scale = Number(t.scaleX || 1)
  },
  { immediate: true }
)

const validateNumbers = (): boolean => {
  const fields: [number, string][] = [
    [form.x, '位置 X'],
    [form.y, '位置 Y'],
    [form.z, '位置 Z'],
    [form.rotY, '旋转 Y'],
    [form.scale, '缩放']
  ]
  for (const [val, label] of fields) {
    if (!Number.isFinite(val)) {
      message.error(`${label}必须是有效数字`)
      return false
    }
  }
  return true
}

const handleSaveTransform = async () => {
  if (!props.object || !validateNumbers()) return
  savingTransform.value = true
  try {
    const res: any = await saveSpace3dTransform({
      packageId: props.packageId,
      objectId: props.object.objectId,
      anchor: { x: form.x, y: form.y, z: form.z },
      rotYDeg: form.rotY,
      scaleX: form.scale,
      scaleY: form.scale,
      scaleZ: form.scale,
      expectedRevision: props.object.transform?.revision
    })
    message.success('变换已保存，刷新后保持一致')
    // 回读由父级刷新详情；本地先按响应结果更新
    if (props.object) {
      props.object.transform = res?.transform || props.object.transform
    }
    emit('reload')
  } catch (err: any) {
    if (err?.code === 409) message.warning(err.message || '版本冲突，请刷新后重试')
  } finally {
    savingTransform.value = false
  }
}

const handlePropose = async () => {
  if (!props.object) return
  proposing.value = true
  proposals.value = []
  selectedCandidate.value = null
  try {
    const res: any = await proposeSpace3dBindings({
      packageId: props.packageId,
      objectIds: props.object.objectId
    })
    const list: any[] = res?.proposals || []
    const mine = list.find((p) => p.objectId === props.object!.objectId)
    proposals.value = mine?.candidates || []
    if (!proposals.value.length) message.info('暂无可匹配的设备候选')
  } finally {
    proposing.value = false
  }
}

const handleSaveBinding = async () => {
  if (!props.object || !selectedCandidate.value) return
  savingBinding.value = true
  try {
    await saveSpace3dBinding({
      packageId: props.packageId,
      objectId: props.object.objectId,
      deviceId: selectedCandidate.value.deviceId,
      instanceId: selectedCandidate.value.instanceId,
      entityId: selectedCandidate.value.entityId,
      source: 'manual',
      expectedRevision: props.object.binding?.revision
    })
    message.success('绑定已保存')
    emit('reload')
  } catch (err: any) {
    if (err?.code === 409) message.warning(err.message || '版本冲突，请刷新后重试')
  } finally {
    savingBinding.value = false
  }
}

const handleUnbind = async () => {
  if (!props.object) return
  unbinding.value = true
  try {
    await saveSpace3dBinding({
      packageId: props.packageId,
      objectId: props.object.objectId,
      unbind: true,
      expectedRevision: props.object.binding?.revision
    })
    message.success('已解绑')
    emit('reload')
  } catch (err: any) {
    if (err?.code === 409) message.warning(err.message || '版本冲突，请刷新后重试')
  } finally {
    unbinding.value = false
  }
}
</script>

<style lang="scss" scoped>
.selected-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.selected-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.selected-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.selected-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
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

.panel-section {
  border-top: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  padding-top: 10px;
}

.section-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
  color: var(--text-primary, var(--color-palette-17407f));
}

.transform-form {
  :deep(.el-form-item) {
    margin-bottom: 10px;
  }
  :deep(.el-input-number) {
    width: 100%;
  }
}

.bind-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.6;
  margin-bottom: 8px;
}

.bind-current {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 8px;
}

.candidate-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 10px 0;
  max-height: 260px;
  overflow: auto;
}

.candidate {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  padding: 8px 10px;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease;

  &.active {
    border-color: var(--el-color-primary, var(--color-palette-1d6ce0));
    background: rgba(29, 108, 224, 0.06);
  }
}

.candidate-main {
  display: flex;
  align-items: center;
  gap: 8px;
}

.candidate-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.candidate-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 3px;
}

.candidate-gaps {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-top: 4px;
}

.gap {
  font-size: 11px;
  color: var(--color-palette-b8860b);
  background: rgba(245, 166, 35, 0.12);
  border-radius: 4px;
  padding: 1px 6px;
}

.bind-actions {
  display: flex;
  gap: 8px;
  margin-top: 4px;
}
</style>
