<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="room-editor">
    <div class="re-head">
      <span class="re-title">{{ creating ? '新建房间' : '编辑房间' }}</span>
      <el-button v-if="creating" link @click="emit('cancel')">取消</el-button>
    </div>

    <el-form label-width="64px" label-position="left" size="small">
      <el-form-item label="房间名">
        <el-input v-model="form.name" placeholder="如：客厅" maxlength="32" />
      </el-form-item>

      <el-form-item label="轮廓">
        <div class="re-shape">
          <el-radio-group v-model="form.shapeType" size="small">
            <el-radio-button :value="1">矩形</el-radio-button>
            <el-radio-button :value="2">多边形</el-radio-button>
          </el-radio-group>
          <el-button type="primary" plain size="small" :disabled="drawing" @click="startDraw">
            {{ drawing ? '正在画布上绘制…' : hasShape ? '重新绘制' : '在画布上绘制' }}
          </el-button>
        </div>
      </el-form-item>

      <el-form-item v-if="hasShape" label="当前">
        <span class="re-meta">{{ shapeSummary }}</span>
      </el-form-item>

      <el-form-item label="面积">
        <div class="re-area">
          <el-input-number v-model="form.areaSqm" :min="0" :precision="2" :step="1" controls-position="right" />
          <span class="re-unit">㎡</span>
          <el-button
            v-if="suggestedArea != null"
            link
            type="primary"
            size="small"
            @click="form.areaSqm = suggestedArea"
          >
            用 {{ suggestedArea }} ㎡
          </el-button>
        </div>
      </el-form-item>
      <div v-if="suggestedArea == null" class="re-tip">户型图未标定比例尺，面积算不出来，只能手填</div>

      <!-- 房间功能类型：决定照度/均匀度标准值；留空按房间名关键词自动匹配 -->
      <el-form-item label="功能类型">
        <el-select
          :model-value="form.roomType || ''"
          clearable
          placeholder="自动匹配"
          class="w-full"
          @update:model-value="onRoomType"
        >
          <el-option
            v-for="opt in roomTypeOptions"
            :key="opt.key"
            :label="`${opt.name}（参考 ${opt.lx} lx）`"
            :value="opt.key"
          />
        </el-select>
      </el-form-item>
    </el-form>

    <div class="re-actions">
      <el-button v-if="!creating" type="primary" size="small" :disabled="!form.name" @click="submit">
        保存
      </el-button>
      <el-button v-if="!creating" type="danger" plain size="small" @click="emit('delete')">删除房间</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 房间轮廓编辑器（右侧属性面板）
 *
 * 只负责两件事：改名字/面积、发起"在画布上重绘"。
 * 真正的坐标由画布产生（拖矩形 / 点多边形），保存也由页面统一调接口 ——
 * 这里不碰坐标，避免"面板改一份、画布改一份"两处算法不一致。
 */
import { computed, reactive, watch } from 'vue'
import type { DesignerRoom } from '@/api/saas/plan/designer'
import { ALL_STANDARD_OPTIONS } from './analysis/standards'

const props = defineProps<{
  room: DesignerRoom | null
  creating: boolean
  drawing: boolean
  /** 由当前轮廓 + 比例尺算出的建议面积；比例尺未标定时为 null */
  suggestedArea: number | null
}>()

const emit = defineEmits<{
  (e: 'save', v: { name: string; areaSqm: number | null }): void
  (e: 'draw', v: { shapeType: number; name: string }): void
  (e: 'delete'): void
  (e: 'cancel'): void
  (e: 'room-type', v: string): void
}>()

const roomTypeOptions = ALL_STANDARD_OPTIONS

const form = reactive<{ name: string; shapeType: number; areaSqm: number | null; roomType: string }>({
  name: '',
  shapeType: 1,
  areaSqm: null,
  roomType: ''
})

watch(
  () => props.room,
  (room) => {
    form.name = room?.name || ''
    form.shapeType = room?.shapeType || 1
    form.areaSqm = room?.areaSqm ?? null
    form.roomType = room?.roomType || ''
  },
  { immediate: true }
)

/** 功能类型变更即时落库：空串 = 清空手动类型，回到按房间名自动匹配 */
const onRoomType = (v: string) => {
  form.roomType = v || ''
  emit('room-type', form.roomType)
}

const hasShape = computed(() => {
  const r = props.room
  if (!r) {
    return false
  }
  if ((r.shapeType ?? 1) === 1) {
    return !!r.rectW && !!r.rectH
  }
  return (r.polygon || []).length >= 3
})

const shapeSummary = computed(() => {
  const r = props.room
  if (!r) {
    return '—'
  }
  if ((r.shapeType ?? 1) === 1) {
    return `矩形 ${fmt(r.rectW)} × ${fmt(r.rectH)} px`
  }
  return `多边形，${(r.polygon || []).length} 个顶点`
})

const fmt = (v: any) => (v == null ? '0' : Number(v).toFixed(0))

/** 发起重绘：把当前选中的形状类型和房间名带出去，画布完成后由父组件落库 */
const startDraw = () => {
  emit('draw', { shapeType: form.shapeType, name: form.name })
}

const submit = () => {
  emit('save', { name: form.name, areaSqm: form.areaSqm ?? null })
}
</script>

<style lang="scss" scoped>
.room-editor {
  padding: 4px 4px;
}

.re-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.re-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.re-shape {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-start;
}

.re-meta {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.re-area {
  display: flex;
  align-items: center;
  gap: 4px;
}

.re-unit {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.re-tip {
  margin: -4px 0 8px 64px;
  font-size: 11px;
  line-height: 1.5;
  color: var(--color-palette-b45309);
}

.re-actions {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

:deep(.el-form-item) {
  margin-bottom: 12px;
}

:deep(.el-input-number) {
  width: 120px;
}
</style>
