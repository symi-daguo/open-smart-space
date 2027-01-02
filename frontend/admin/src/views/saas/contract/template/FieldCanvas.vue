<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="field-canvas">
    <div v-if="!imageUrl" class="canvas-empty">
      <Icon icon="ep:picture" :size="26" />
      <div class="empty-title">第 {{ pageNo }} 页还没有标注底图</div>
      <div class="empty-sub">
        先上传一张与 PDF 版面一致的截图，再在图上拖拽框出字段位置
      </div>
    </div>

    <div v-else ref="areaRef" class="canvas-area" @contextmenu.prevent>
      <img :src="imageUrl" class="base-img" alt="" draggable="false" />

      <!-- 拖画层在下，已有字段框在上：框才能优先接住 pointerdown -->
      <div
        class="draw-layer"
        @pointerdown="onDrawDown"
        @pointermove="onDrawMove"
        @pointerup="onDrawUp"
        @pointercancel="onDrawUp"
      >
        <div v-if="drawing" class="draw-rect" :style="rectStyle(drawing)"></div>
      </div>

      <div
        v-for="field in fields"
        :key="field.key"
        class="field-box"
        :class="{ active: field.key === selectedKey }"
        :style="boxStyle(field)"
        @pointerdown="onBoxDown($event, field)"
      >
        <span class="field-tag">{{ field.label || field.key }}</span>
        <span class="field-del" @pointerdown.stop @click.stop="emit('remove', field.key)">
          <Icon icon="ep:close" :size="11" />
        </span>
        <span class="resize-handle" @pointerdown.stop="onResizeDown($event, field)"></span>
      </div>
    </div>

    <div v-if="imageUrl" class="canvas-tip">
      在底图上按住拖拽即可新建字段框；拖动框体移动、拖右下角改大小，× 删除
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { onBeforeUnmount, ref } from 'vue'
import type { TemplateFieldVO } from '@/api/saas/contract'
import { MIN_BOX_PCT, clampPct, pointsToRect, type PctRect } from './coord'

defineOptions({ name: 'ContractFieldCanvas' })

const props = defineProps({
  /** 当前页的标注底图 */
  imageUrl: { type: String, default: '' },
  /** 当前页已有字段 */
  fields: { type: Array as () => TemplateFieldVO[], default: () => [] },
  selectedKey: { type: String, default: '' },
  pageNo: { type: Number, default: 1 }
})

const emit = defineEmits<{
  (e: 'create', rect: PctRect): void
  (e: 'select', key: string): void
  (e: 'update', key: string, rect: PctRect): void
  (e: 'remove', key: string): void
}>()

const areaRef = ref<HTMLElement>()
const drawing = ref<PctRect | null>(null)

const COLORS = [PALETTE['2157ac'], PALETTE['0ea5e9'], PALETTE['10b981'], PALETTE['f59e0b'], PALETTE['ef4444'], PALETTE['8b5cf6'], PALETTE['14b8a6'], PALETTE['f97316']]

/** 按 key 取色：稳定，删掉别的字段不会让颜色整体串位 */
const colorOf = (key: string) => {
  let hash = 0
  for (let i = 0; i < key.length; i++) hash = (hash * 31 + key.charCodeAt(i)) % 9973
  return COLORS[hash % COLORS.length]
}

/** 字段存的是 x/y/width/height，和内部拖拽用的 w/h 只差命名，这里做一次转换 */
const toRect = (field: TemplateFieldVO): PctRect => ({
  x: field.x,
  y: field.y,
  w: field.width,
  h: field.height
})

const rectStyle = (rect: PctRect) => ({
  left: rect.x + '%',
  top: rect.y + '%',
  width: rect.w + '%',
  height: rect.h + '%'
})

const boxStyle = (field: TemplateFieldVO) => {
  const color = colorOf(field.key)
  return {
    ...rectStyle(toRect(field)),
    borderColor: color,
    background: color + '1f',
    boxShadow: field.key === props.selectedKey ? `0 0 0 1px ${color}` : 'none'
  }
}

/**
 * 指针位置 → 底图内的百分比
 *
 * 除以 getBoundingClientRect 的宽高，等于同时完成了「显示尺寸 → 底图原始尺寸」的换算：
 * 底图显示 800px 还是 400px 都不影响结果，所以不需要单独存底图像素尺寸。
 */
const pointOf = (e: PointerEvent): { x: number; y: number } => {
  const el = areaRef.value
  if (!el) return { x: 0, y: 0 }
  const rect = el.getBoundingClientRect()
  if (rect.width === 0 || rect.height === 0) return { x: 0, y: 0 }
  return {
    x: clampPct(((e.clientX - rect.left) / rect.width) * 100),
    y: clampPct(((e.clientY - rect.top) / rect.height) * 100)
  }
}

// ---------------- 新建：拖出矩形 ----------------
const startPoint = ref<{ x: number; y: number } | null>(null)

const onDrawDown = (e: PointerEvent) => {
  if (e.button !== 0) return
  const p = pointOf(e)
  startPoint.value = p
  drawing.value = { x: p.x, y: p.y, w: 0, h: 0 }
  ;(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)
  // 点空白处 = 取消选中
  if (props.selectedKey) emit('select', '')
}

const onDrawMove = (e: PointerEvent) => {
  if (!startPoint.value) return
  drawing.value = pointsToRect(startPoint.value, pointOf(e))
}

const onDrawUp = () => {
  if (!startPoint.value) return
  const rect = drawing.value
  startPoint.value = null
  drawing.value = null
  if (!rect) return
  // 手抖点一下会得到 0.1% 的框，直接丢掉，避免产生一堆看不见的字段
  if (rect.w < MIN_BOX_PCT || rect.h < MIN_BOX_PCT) return
  emit('create', rect)
}

// ---------------- 拖动已有框 ----------------
interface DragCtx {
  key: string
  startRect: PctRect
  start: { x: number; y: number }
}

let moveCtx: DragCtx | null = null
let resizeCtx: DragCtx | null = null

const onBoxDown = (e: PointerEvent, field: TemplateFieldVO) => {
  if (e.button !== 0) return
  emit('select', field.key)
  moveCtx = { key: field.key, startRect: toRect(field), start: pointOf(e) }
  window.addEventListener('pointermove', onMoveMove)
  window.addEventListener('pointerup', stopDrag)
}

const onMoveMove = (e: PointerEvent) => {
  if (!moveCtx) return
  const p = pointOf(e)
  const r = moveCtx.startRect
  // 夹在画布内：不允许把框拖出底图，否则坐标会超出后端允许范围
  const x = clampPct(Math.min(Math.max(r.x + (p.x - moveCtx.start.x), 0), 100 - r.w))
  const y = clampPct(Math.min(Math.max(r.y + (p.y - moveCtx.start.y), 0), 100 - r.h))
  emit('update', moveCtx.key, { ...r, x, y })
}

const onResizeDown = (e: PointerEvent, field: TemplateFieldVO) => {
  if (e.button !== 0) return
  emit('select', field.key)
  resizeCtx = { key: field.key, startRect: toRect(field), start: pointOf(e) }
  window.addEventListener('pointermove', onResizeMove)
  window.addEventListener('pointerup', stopDrag)
}

const onResizeMove = (e: PointerEvent) => {
  if (!resizeCtx) return
  const p = pointOf(e)
  const r = resizeCtx.startRect
  const w = Math.min(Math.max(p.x - r.x, MIN_BOX_PCT), 100 - r.x)
  const h = Math.min(Math.max(p.y - r.y, MIN_BOX_PCT), 100 - r.y)
  emit('update', resizeCtx.key, { ...r, w, h })
}

const stopDrag = () => {
  moveCtx = null
  resizeCtx = null
  window.removeEventListener('pointermove', onMoveMove)
  window.removeEventListener('pointermove', onResizeMove)
  window.removeEventListener('pointerup', stopDrag)
}

onBeforeUnmount(stopDrag)
</script>

<style lang="scss" scoped>
.field-canvas {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.canvas-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 360px;
  border: 1px dashed var(--border-strong, var(--color-palette-d8d8e4));
  border-radius: 8px;
  color: var(--text-placeholder, var(--color-palette-a8a8b8));
  background: var(--surface-subtle, var(--color-palette-f7f7fa));
}

.empty-title {
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
}

.empty-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.canvas-area {
  position: relative;
  width: 100%;
  line-height: 0;
  user-select: none;
  /* 触屏上拖动时不要滚动页面，否则框会画飞 */
  touch-action: none;
  /* 不能用 overflow:hidden —— 框的删除按钮和缩放手柄挂在框外 -8px，会被裁掉 */
  border-radius: 8px;
  box-shadow: 0 0 0 1px var(--border-base, var(--color-palette-e7e7ef));
}

.base-img {
  display: block;
  width: 100%;
  height: auto;
  border-radius: 8px;
  pointer-events: none;
}

.draw-layer {
  position: absolute;
  inset: 0;
  cursor: crosshair;
}

.draw-rect {
  position: absolute;
  border: 1px dashed var(--brand-primary, var(--color-palette-2157ac));
  background: rgb(33 87 172 / 12%);
}

.field-box {
  position: absolute;
  box-sizing: border-box;
  border: 1px solid;
  border-radius: 4px;
  cursor: move;
  line-height: 1;
  overflow: visible;

  &.active {
    z-index: 3;
  }
}

.field-tag {
  position: absolute;
  top: 0;
  left: 0;
  max-width: 100%;
  padding: 4px 4px;
  font-size: 10px;
  line-height: 14px;
  color: var(--color-palette-ffffff);
  background: rgb(0 0 0 / 45%);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  pointer-events: none;
}

.field-del {
  position: absolute;
  top: -8px;
  right: -8px;
  display: none;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  color: var(--color-palette-ffffff);
  background: var(--color-palette-ef4444);
  cursor: pointer;
}

.field-box:hover .field-del,
.field-box.active .field-del {
  display: flex;
}

.resize-handle {
  position: absolute;
  right: -4px;
  bottom: -4px;
  width: 10px;
  height: 10px;
  border: 1px solid var(--color-palette-ffffff);
  border-radius: 4px;
  background: var(--brand-primary, var(--color-palette-2157ac));
  cursor: nwse-resize;
}

.canvas-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
