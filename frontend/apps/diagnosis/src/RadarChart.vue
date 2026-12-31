<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps<{
  labels: string[]
  values: number[]
}>()

const canvas = ref<HTMLCanvasElement | null>(null)
let ro: ResizeObserver | null = null

const LINE = '#409eff'
const FILL = 'rgba(64, 158, 255, 0.22)'
const GRID = '#e4e7ed'
const TEXT = '#606266'

function draw() {
  const el = canvas.value
  if (!el) return

  const dpr = window.devicePixelRatio || 1
  const size = el.clientWidth || 300
  el.width = Math.round(size * dpr)
  el.height = Math.round(size * dpr)

  const ctx = el.getContext('2d')
  if (!ctx) return
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  ctx.clearRect(0, 0, size, size)

  const n = props.labels.length
  if (n < 3) return

  const cx = size / 2
  const cy = size / 2
  const radius = size / 2 - 40 // 给标签留位置
  const angle = (i: number) => (Math.PI * 2 * i) / n - Math.PI / 2
  const clamp = (v: number) => Math.max(0, Math.min(100, v))

  // 同心网格
  for (let ring = 1; ring <= 4; ring++) {
    const r = (radius * ring) / 4
    ctx.beginPath()
    for (let i = 0; i < n; i++) {
      const x = cx + r * Math.cos(angle(i))
      const y = cy + r * Math.sin(angle(i))
      if (i === 0) ctx.moveTo(x, y)
      else ctx.lineTo(x, y)
    }
    ctx.closePath()
    ctx.strokeStyle = GRID
    ctx.lineWidth = 1
    ctx.stroke()
  }

  // 轴线
  for (let i = 0; i < n; i++) {
    ctx.beginPath()
    ctx.moveTo(cx, cy)
    ctx.lineTo(cx + radius * Math.cos(angle(i)), cy + radius * Math.sin(angle(i)))
    ctx.strokeStyle = GRID
    ctx.stroke()
  }

  // 数据多边形
  ctx.beginPath()
  props.values.forEach((v, i) => {
    const r = (radius * clamp(v)) / 100
    const x = cx + r * Math.cos(angle(i))
    const y = cy + r * Math.sin(angle(i))
    if (i === 0) ctx.moveTo(x, y)
    else ctx.lineTo(x, y)
  })
  ctx.closePath()
  ctx.fillStyle = FILL
  ctx.fill()
  ctx.strokeStyle = LINE
  ctx.lineWidth = 2
  ctx.stroke()

  // 顶点
  props.values.forEach((v, i) => {
    const r = (radius * clamp(v)) / 100
    ctx.beginPath()
    ctx.arc(cx + r * Math.cos(angle(i)), cy + r * Math.sin(angle(i)), 3, 0, Math.PI * 2)
    ctx.fillStyle = LINE
    ctx.fill()
  })

  // 维度标签
  ctx.fillStyle = TEXT
  ctx.font = '12px -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  props.labels.forEach((label, i) => {
    const r = radius + 22
    ctx.fillText(label, cx + r * Math.cos(angle(i)), cy + r * Math.sin(angle(i)))
  })
}

onMounted(() => {
  draw()
  if (typeof ResizeObserver !== 'undefined' && canvas.value) {
    ro = new ResizeObserver(() => draw())
    ro.observe(canvas.value)
  }
})

watch(() => [props.labels, props.values], draw, { deep: true })

onBeforeUnmount(() => {
  ro?.disconnect()
  ro = null
})
</script>

<template>
  <canvas ref="canvas" class="radar" role="img" aria-label="六维能力雷达图"></canvas>
</template>

<style scoped>
.radar {
  display: block;
  width: 100%;
  max-width: 340px;
  aspect-ratio: 1 / 1;
  margin: 4px auto 8px;
}
</style>
