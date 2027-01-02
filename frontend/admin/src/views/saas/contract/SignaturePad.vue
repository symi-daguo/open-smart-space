<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="sign-pad" :style="{ height: height + 'px' }">
    <canvas
      ref="canvasRef"
      class="pad-canvas"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
    ></canvas>
    <div v-if="!hasInk()" class="pad-placeholder">
      <Icon icon="ep:edit-pen" :size="18" />
      在此手写签名
    </div>
    <div class="pad-baseline"></div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { onBeforeUnmount, onMounted, ref } from 'vue'

/**
 * Canvas 手写板
 *
 * 有三个坑必须处理，否则「看着能用、存下来是糊的」：
 *  1. 高分屏：canvas 的 width/height 是像素缓冲，CSS 尺寸是显示尺寸。
 *     不乘 devicePixelRatio，Retina 上等于用 1x 渲染再被拉伸，笔迹必然发虚。
 *  2. 透明背景：全程只用 clearRect 清屏，从不 fillRect 白色底，
 *     导出 toDataURL('image/png') 才能直接叠到 PDF 上。
 *  3. 尺寸变化：弹窗打开/窗口缩放会让 CSS 尺寸变，必须重设缓冲并整体重绘，
 *     否则笔迹被横向拉扁。
 */

const props = defineProps({
  /** 笔迹粗细（CSS px） */
  penWidth: { type: Number, default: 3 },
  /** 画板高度（px） */
  height: { type: Number, default: 200 },
  color: { type: String, default: PALETTE['17407f'] }
})

const emit = defineEmits<{ (e: 'change'): void }>()

interface Point {
  x: number
  y: number
}

interface Stroke {
  points: Point[]
  width: number
  color: string
}

const canvasRef = ref<HTMLCanvasElement>()
const strokes = ref<Stroke[]>([])
let current: Stroke | null = null
let ctx: CanvasRenderingContext2D | null = null
/** CSS 尺寸，绘制坐标与 clearRect 都用它 */
let cssW = 0
let cssH = 0
let observer: ResizeObserver | null = null

const hasInk = () => strokes.value.length > 0

/** 画一条笔画：用相邻点中点做二次贝塞尔，比直连折线顺滑 */
const paint = (stroke: Stroke) => {
  if (!ctx) return
  const pts = stroke.points
  if (pts.length === 0) return
  ctx.strokeStyle = stroke.color
  ctx.fillStyle = stroke.color
  ctx.lineWidth = stroke.width
  ctx.lineJoin = 'round'
  ctx.lineCap = 'round'
  ctx.beginPath()
  if (pts.length === 1) {
    // 点一下也要留痕，否则用户以为没画上
    ctx.arc(pts[0].x, pts[0].y, stroke.width / 2, 0, Math.PI * 2)
    ctx.fill()
    return
  }
  ctx.moveTo(pts[0].x, pts[0].y)
  for (let i = 1; i < pts.length - 1; i++) {
    const midX = (pts[i].x + pts[i + 1].x) / 2
    const midY = (pts[i].y + pts[i + 1].y) / 2
    ctx.quadraticCurveTo(pts[i].x, pts[i].y, midX, midY)
  }
  const last = pts[pts.length - 1]
  ctx.lineTo(last.x, last.y)
  ctx.stroke()
}

const redraw = () => {
  if (!ctx) return
  // 只清不填 —— 背景保持透明
  ctx.clearRect(0, 0, cssW, cssH)
  strokes.value.forEach(paint)
  if (current) paint(current)
}

/** 按 dpr 重建像素缓冲，再把已有笔画整体重绘到新的坐标系里 */
const resize = () => {
  const canvas = canvasRef.value
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  if (rect.width < 1 || rect.height < 1) return
  const dpr = window.devicePixelRatio || 1
  cssW = rect.width
  cssH = rect.height
  canvas.width = Math.round(rect.width * dpr)
  canvas.height = Math.round(rect.height * dpr)
  ctx = canvas.getContext('2d')
  if (!ctx) return
  // setTransform 而不是 scale：resize 会重置变换，重复 scale 会越画越粗
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  redraw()
}

const pointOf = (e: PointerEvent): Point => {
  const rect = (canvasRef.value as HTMLCanvasElement).getBoundingClientRect()
  return { x: e.clientX - rect.left, y: e.clientY - rect.top }
}

const onPointerDown = (e: PointerEvent) => {
  // 鼠标只认左键；触屏/触控笔 pointerType 是 touch/pen，button 恒为 0
  if (e.pointerType === 'mouse' && e.button !== 0) return
  e.preventDefault()
  const canvas = canvasRef.value as HTMLCanvasElement
  // 捕获指针：手指滑出画板再松开也能收到 pointerup，不会留下一条「永远画不完」的线
  canvas.setPointerCapture(e.pointerId)
  current = { points: [pointOf(e)], width: props.penWidth, color: props.color }
  redraw()
}

const onPointerMove = (e: PointerEvent) => {
  if (!current) return
  e.preventDefault()
  const p = pointOf(e)
  const pts = current.points
  const last = pts[pts.length - 1]
  // 1px 内的抖动不采样，点太密只会让路径变脏
  if (Math.hypot(p.x - last.x, p.y - last.y) < 1) return
  pts.push(p)
  redraw()
}

const onPointerUp = (e: PointerEvent) => {
  if (!current) return
  const canvas = canvasRef.value as HTMLCanvasElement
  if (canvas.hasPointerCapture(e.pointerId)) canvas.releasePointerCapture(e.pointerId)
  // 只有一个点（点了一下）也保留，撤销时能撤掉
  strokes.value = [...strokes.value, current]
  current = null
  redraw()
  emit('change')
}

const undo = () => {
  if (strokes.value.length === 0) return
  strokes.value = strokes.value.slice(0, -1)
  redraw()
  emit('change')
}

const clear = () => {
  strokes.value = []
  current = null
  redraw()
  emit('change')
}

/** 导出透明背景 PNG */
const toDataURL = () => {
  const canvas = canvasRef.value
  if (!canvas) return ''
  return canvas.toDataURL('image/png')
}

onMounted(() => {
  resize()
  if (typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => resize())
    if (canvasRef.value) observer.observe(canvasRef.value)
  }
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
})

defineExpose({ undo, clear, toDataURL, hasInk })
</script>

<style lang="scss" scoped>
.sign-pad {
  position: relative;
  width: 100%;
  border: 1px dashed var(--border-strong, var(--color-palette-d8d8e4));
  border-radius: 8px;
  background: var(--color-palette-ffffff);
  overflow: hidden;
}

.pad-canvas {
  display: block;
  width: 100%;
  height: 100%;
  cursor: crosshair;
  /* 触屏拖动时不要触发页面滚动/缩放 */
  touch-action: none;
}

.pad-placeholder {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 13px;
  color: var(--text-placeholder, var(--color-palette-a8a8b8));
  pointer-events: none;
}

.pad-baseline {
  position: absolute;
  left: 24px;
  right: 24px;
  bottom: 56px;
  border-bottom: 1px dashed var(--border-base, var(--color-palette-e7e7ef));
  pointer-events: none;
}
</style>
