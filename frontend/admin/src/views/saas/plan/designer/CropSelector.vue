<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    可视化裁剪框

    为什么要单独做一个：楼层设置里的四个数字（X/Y/宽/高）能精确微调，
    但门店不知道「填 320 到底切掉多少」—— 只能保存、回画布看、不对再改回来，
    一轮下来四五次往返。这里直接把图铺开、框拖给你看，一次到位。

    四个数字仍然保留：拖完想再精确修 1px，还是数字输入更靠谱。
  -->
  <div class="crop-sel">
    <div ref="stageRef" class="crop-sel__stage" @mousedown="onStageDown">
      <img
        v-if="imageUrl"
        :src="imageUrl"
        class="crop-sel__img"
        draggable="false"
        @load="onImgLoad"
        @error="loadError = true"
      />
      <div v-else class="crop-sel__empty">这个楼层还没有上传平面图</div>

      <!-- 遮罩：框外压暗，一眼看出裁掉了什么 -->
      <template v-if="ready">
        <div class="crop-sel__mask" :style="maskTop" />
        <div class="crop-sel__mask" :style="maskBottom" />
        <div class="crop-sel__mask" :style="maskLeft" />
        <div class="crop-sel__mask" :style="maskRight" />

        <div class="crop-sel__box" :style="boxStyle" @mousedown.stop="onBoxDown">
          <span
            v-for="h in HANDLES"
            :key="h"
            class="crop-sel__handle"
            :class="`is-${h}`"
            @mousedown.stop="onHandleDown($event, h)"
          />
          <!-- 三分线：对位参考，裁完不容易歪 -->
          <i class="crop-sel__grid crop-sel__grid--v1" />
          <i class="crop-sel__grid crop-sel__grid--v2" />
          <i class="crop-sel__grid crop-sel__grid--h1" />
          <i class="crop-sel__grid crop-sel__grid--h2" />
        </div>
      </template>
    </div>

    <div class="crop-sel__bar">
      <span class="crop-sel__size">
        裁剪范围 {{ Math.round(local.w) }} × {{ Math.round(local.h) }} px
        <template v-if="imgW"> · 原图 {{ imgW }} × {{ imgH }}</template>
      </span>
      <div class="crop-sel__ops">
        <el-button size="small" @click="fitToContent">按建筑自动识别</el-button>
        <el-button size="small" text @click="resetAll">整张图</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 可视化裁剪框
 *
 * <p>坐标全部用**原图像素**存储（`cropX/Y/W/H`），显示时按图片实际渲染尺寸换算。
 * 用像素不用百分比：换图尺寸百分比会漂，像素不会。
 */
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { detectContentBounds } from '../viewer/imageBounds'

const props = defineProps<{
  /** 平面图地址 */
  imageUrl?: string
  cropX?: number | null
  cropY?: number | null
  cropW?: number | null
  cropH?: number | null
}>()

const emit = defineEmits<{
  change: [value: { x: number; y: number; w: number; h: number } | null]
}>()

/** 8 个拖拽点：四角 + 四边 */
const HANDLES = ['nw', 'n', 'ne', 'e', 'se', 's', 'sw', 'w'] as const
type Handle = (typeof HANDLES)[number]

const stageRef = ref<HTMLElement>()
const imgW = ref(0)
const imgH = ref(0)
/** 图片在容器里的显示尺寸（等比缩放后） */
const dispW = ref(0)
const dispH = ref(0)
const loadError = ref(false)

/** 当前裁剪（原图像素），空表示整张图 */
const local = ref({ x: 0, y: 0, w: 0, h: 0 })

const ready = computed(() => imgW.value > 0 && local.value.w > 0)
const scale = computed(() => (imgW.value > 0 ? dispW.value / imgW.value : 1))

const onImgLoad = (e: Event) => {
  loadError.value = false
  const img = e.target as HTMLImageElement
  imgW.value = img.naturalWidth
  imgH.value = img.naturalHeight
  // 显示尺寸受容器宽度约束，等比缩放
  const maxW = stageRef.value?.clientWidth || 720
  const ratio = Math.min(1, maxW / imgW.value)
  dispW.value = Math.round(imgW.value * ratio)
  dispH.value = Math.round(imgH.value * ratio)
  applyFromProps()
}

/** 外部四值 → 内部（空则整张图） */
const applyFromProps = () => {
  const w = Number(props.cropW)
  const h = Number(props.cropH)
  if (Number.isFinite(w) && Number.isFinite(h) && w > 0 && h > 0) {
    local.value = { x: Number(props.cropX) || 0, y: Number(props.cropY) || 0, w, h }
  } else {
    local.value = { x: 0, y: 0, w: imgW.value, h: imgH.value }
  }
}

watch(() => [props.cropX, props.cropY, props.cropW, props.cropH, props.imageUrl], applyFromProps)

/** 拖拽状态 */
const drag = ref<{ mode: 'move' | Handle; sx: number; sy: number; box: typeof local.value } | null>(null)

const clampBox = (b: { x: number; y: number; w: number; h: number }) => {
  // 最小 40 个原图像素：再小就没法点了
  const minPx = Math.min(40, imgW.value || 40)
  let w = Math.max(minPx, Math.min(b.w, imgW.value))
  let h = Math.max(minPx, Math.min(b.h, imgH.value))
  let x = Math.max(0, Math.min(b.x, imgW.value - w))
  let y = Math.max(0, Math.min(b.y, imgH.value - h))
  return { x: Math.round(x), y: Math.round(y), w: Math.round(w), h: Math.round(h) }
}

const onStageDown = (e: MouseEvent) => {
  // 点空白 = 从原点开始新框
  if (!ready.value) {
    return
  }
  const rect = stageRef.value?.getBoundingClientRect()
  if (!rect) {
    return
  }
  const x = (e.clientX - rect.left) / scale.value
  const y = (e.clientY - rect.top) / scale.value
  local.value = clampBox({ x, y, w: 200, h: 200 })
  emit('change', local.value)
}

const onBoxDown = (e: MouseEvent) => {
  startDrag(e, 'move')
}

const onHandleDown = (e: MouseEvent, h: Handle) => {
  startDrag(e, h)
}

const startDrag = (e: MouseEvent, mode: 'move' | Handle) => {
  drag.value = { mode, sx: e.clientX, sy: e.clientY, box: { ...local.value } }
  window.addEventListener('mousemove', onMove)
  window.addEventListener('mouseup', onUp)
}

const onMove = (e: MouseEvent) => {
  const d = drag.value
  if (!d) {
    return
  }
  const dx = (e.clientX - d.sx) / scale.value
  const dy = (e.clientY - d.sy) / scale.value
  const b = { ...d.box }

  if (d.mode === 'move') {
    b.x += dx
    b.y += dy
  } else {
    if (d.mode.includes('w')) {
      b.x += dx
      b.w -= dx
    }
    if (d.mode.includes('e')) {
      b.w += dx
    }
    if (d.mode.includes('n')) {
      b.y += dy
      b.h -= dy
    }
    if (d.mode.includes('s')) {
      b.h += dy
    }
  }
  local.value = clampBox(b)
}

const onUp = () => {
  drag.value = null
  window.removeEventListener('mousemove', onMove)
  window.removeEventListener('mouseup', onUp)
  emit('change', local.value)
}

/** 遮罩：框外压暗 */
const px = (v: number) => `${Math.round(v * scale.value)}px`
const maskTop = computed(() => ({ height: px(local.value.y), top: '0', left: '0', right: '0' }))
const maskBottom = computed(() => ({
  top: px(local.value.y + local.value.h),
  bottom: '0',
  left: '0',
  right: '0'
}))
const maskLeft = computed(() => ({
  top: px(local.value.y),
  height: px(local.value.h),
  left: '0',
  width: px(local.value.x)
}))
const maskRight = computed(() => ({
  top: px(local.value.y),
  height: px(local.value.h),
  left: px(local.value.x + local.value.w),
  right: '0'
}))

const boxStyle = computed(() => ({
  left: px(local.value.x),
  top: px(local.value.y),
  width: px(local.value.w),
  height: px(local.value.h)
}))

/** 按建筑自动识别（和演示页同一个检测函数，识别出来什么画布就裁成什么） */
const fitToContent = async () => {
  if (!props.imageUrl) {
    ElMessage.warning('这个楼层还没有上传平面图')
    return
  }
  const box = await detectContentBounds(props.imageUrl)
  if (!box) {
    ElMessage.warning('这张图识别不出建筑范围（可能是纯色或跨域），请手动拖框')
    return
  }
  local.value = clampBox({ x: box.x, y: box.y, w: box.w, h: box.h })
  emit('change', local.value)
}

/** 整张图（等于不裁） */
const resetAll = () => {
  local.value = { x: 0, y: 0, w: imgW.value, h: imgH.value }
  emit('change', null)
}
</script>

<style lang="scss" scoped src="./CropSelector.scss"></style>
