<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div
    ref="viewportRef"
    class="canvas-viewport"
    :class="{ 'is-grabbing': !!panDrag, 'is-drawing': mode !== 'view' }"
    @mousedown="onViewportDown"
    @mousemove="onViewportMove"
    @dblclick="onDblClick"
    @wheel.prevent="onWheel"
    @dragover.prevent="onDragOver"
    @drop.prevent="onDrop"
  >
    <div v-if="!floorplan" class="canvas-empty">
      <el-empty description="还没有户型图，先在顶部添加一张" :image-size="80" />
    </div>

    <div v-else class="canvas-stage" :style="stageStyle">
      <img
        class="floor-img"
        :src="floorplan.imageUrl"
        :width="imgW"
        :height="imgH"
        draggable="false"
        alt="户型图"
        :style="{ opacity: 1 - baseMapFade / 100 }"
        @load="onImgLoad"
      />

      <!-- 房间轮廓层：整层 pointer-events:none，只有形状本身接收事件，
           否则 SVG 会挡住底图，空白处按不下去也就平移不了画布 -->
      <svg class="room-layer" :width="imgW" :height="imgH" :viewBox="`0 0 ${imgW} ${imgH}`">
        <g v-for="room in rooms" :key="room.id">
          <rect
            v-if="isRect(room)"
            class="room-shape"
            :class="{ 'is-selected': isSelected('room', room.id) }"
            :x="rectOf(room).x"
            :y="rectOf(room).y"
            :width="rectOf(room).w"
            :height="rectOf(room).h"
            :fill="fillOf(room)"
            :stroke="strokeOf(room)"
            :stroke-width="strokeW"
            rx="2"
            @mousedown="onRoomDown($event, room)"
          />
          <polygon
            v-else
            class="room-shape"
            :class="{ 'is-selected': isSelected('room', room.id) }"
            :points="polygonOf(room)"
            :fill="fillOf(room)"
            :stroke="strokeOf(room)"
            :stroke-width="strokeW"
            @mousedown="onRoomDown($event, room)"
          />
          <!-- 房间名：字号按 1/zoom 反向抵消，视觉上恒定 12px -->
          <text
            class="room-label"
            :x="labelOf(room).x"
            :y="labelOf(room).y"
            :font-size="12 / zoom"
            stroke-width="0"
          >
            {{ room.name }}
          </text>
        </g>

        <rect
          v-if="draftRect"
          :x="draftRect.x"
          :y="draftRect.y"
          :width="draftRect.w"
          :height="draftRect.h"
          fill="rgba(33,87,172,0.12)"
          style="stroke: var(--accent-text)"
          :stroke-width="strokeW"
          stroke-dasharray="6 4"
        />
        <!-- 标定比例尺时拉的线：两端画小圆点，中间一条虚线 + 像素长度 -->
        <g v-if="calibLine">
          <line
            :x1="calibLine.x1"
            :y1="calibLine.y1"
            :x2="calibLine.x2"
            :y2="calibLine.y2"
            stroke="var(--color-palette-e8590c)"
            :stroke-width="2 / zoom"
            stroke-dasharray="8 4"
          />
          <circle :cx="calibLine.x1" :cy="calibLine.y1" :r="4 / zoom" fill="var(--color-palette-e8590c)" />
          <circle :cx="calibLine.x2" :cy="calibLine.y2" :r="4 / zoom" fill="var(--color-palette-e8590c)" />
          <text
            :x="(calibLine.x1 + calibLine.x2) / 2"
            :y="(calibLine.y1 + calibLine.y2) / 2 - 8 / zoom"
            :font-size="13 / zoom"
            fill="var(--color-palette-e8590c)"
            text-anchor="middle"
          >
            {{ Math.round(Math.hypot(calibLine.x2 - calibLine.x1, calibLine.y2 - calibLine.y1)) }} px
          </text>
        </g>

        <polyline
          v-if="draftPoints.length"
          :points="draftLine"
          fill="rgba(33,87,172,0.08)"
          style="stroke: var(--accent-text)"
          :stroke-width="strokeW"
          stroke-dasharray="6 4"
        />
        <circle
          v-for="(p, i) in draftPoints"
          :key="'dp' + i"
          :cx="p.x"
          :cy="p.y"
          :r="3 / zoom"
          style="fill: var(--accent-text)"
        />
      </svg>

      <!-- 墙层：画在房间之上、点位之下。
           墙是真实结构（要参与光照与信号计算），房间只是区域提示，所以墙在上。 -->
      <svg class="wall-layer" :width="imgW" :height="imgH" :viewBox="`0 0 ${imgW} ${imgH}`">
        <g v-for="wall in walls || []" :key="wall.id">
          <line
            class="wall-seg"
            :class="{ 'is-selected': isSelected('wall', wall.id) }"
            :x1="num(wall.x1)"
            :y1="num(wall.y1)"
            :x2="num(wall.x2)"
            :y2="num(wall.y2)"
            :stroke="wallColor(wall)"
            :stroke-opacity="wallOpacity(wall)"
            :stroke-width="wallWidth(wall)"
            stroke-linecap="round"
            @mousedown="onWallDown($event, wall)"
          />
          <!-- 门窗：画成端点上的小圆点。开=绿、关=灰红，比画线段更省事也更清楚 -->
          <circle
            v-for="op in wall.openings || []"
            :key="op.id"
            class="opening-dot"
            :cx="openingMark(wall, op).x"
            :cy="openingMark(wall, op).y"
            :r="op.openingType === 2 ? 5 : 6"
            :fill="op.open ? 'var(--el-color-success)' : 'var(--el-color-danger)'"
            :stroke="'var(--el-bg-color)'"
            stroke-width="1.5"
          >
            <title>{{ op.stateText }}</title>
          </circle>
        </g>

        <!-- 画墙预览：起点 → 当前鼠标 -->
        <line
          v-if="wallPreview"
          class="wall-preview"
          :x1="wallPreview.x1"
          :y1="wallPreview.y1"
          :x2="wallPreview.x2"
          :y2="wallPreview.y2"
          :stroke="draftWallColor"
          :stroke-width="wallThickness"
          stroke-dasharray="6 4"
          stroke-linecap="round"
        />
        <!-- 当前锚点：画连续墙时一直可见，告诉用户「下一段从这里开始」 -->
        <circle
          v-if="wallAnchorPoint"
          :cx="wallAnchorPoint.x"
          :cy="wallAnchorPoint.y"
          r="4"
          fill="var(--el-color-primary)"
        />
      </svg>

      <!-- 热力叠加层：照度 / WiFi 网格色带 + 不达标红框，压在底图与墙体之上、点位之下 -->
      <canvas
        v-if="heatmap"
        data-testid="heatmap-overlay"
        ref="heatmapRef"
        class="heatmap-overlay"
        :width="imgW"
        :height="imgH"
      />

      <!-- 尺寸标注层：两点一线 + 长度文案；点选选中，双击删除 -->
      <svg
        class="dimension-layer"
        data-testid="dimension-layer"
        :width="imgW"
        :height="imgH"
        :viewBox="`0 0 ${imgW} ${imgH}`"
      >
        <g
          v-for="dim in dimensions"
          :key="dim.id"
          class="dim-line"
          :class="{ 'is-selected': isSelected('dimension', dim.id) }"
          @mousedown="onDimensionDown($event, dim)"
          @dblclick="emit('dimension-delete', dim)"
        >
          <line :x1="dim.x1" :y1="dim.y1" :x2="dim.x2" :y2="dim.y2" />
          <circle :cx="dim.x1" :cy="dim.y1" r="3" />
          <circle :cx="dim.x2" :cy="dim.y2" r="3" />
          <text :x="(dim.x1 + dim.x2) / 2" :y="(dim.y1 + dim.y2) / 2 - 6 / zoom" :font-size="12 / zoom">
            {{ dimensionLabel(dim) }}
          </text>
        </g>
        <g v-if="dimAnchor && dimCursor" class="dim-preview">
          <line :x1="dimAnchor.x" :y1="dimAnchor.y" :x2="dimCursor.x" :y2="dimCursor.y" stroke-dasharray="5 4" />
        </g>
      </svg>

      <!-- 点位：外层定坐标（原图像素），内层 scale(1/zoom) 抵消缩放，
           所以无论画布放大到 4 倍还是缩到 0.2 倍，图标始终是 22px 左右 -->
      <div
        v-for="item in placedItems"
        :key="item.id"
        class="canvas-point"
        :class="{
          'is-selected': isSelected('item', item.id),
          'is-dragging': isDraggingItem(item),
          'is-disabled': isDisabled(item.id),
          'is-on': item.deviceVisual && item.deviceVisual.source === 'local' && item.deviceVisual.on
        }"
        :style="{ left: pointPos(item).x + 'px', top: pointPos(item).y + 'px' }"
        @mousedown="onItemDown($event, item)"
      >
        <div
          class="point-inner"
          :style="{
            // 尺寸下沉到点位级：主灯该比小传感器大一圈。缩放时反向抵消，视觉尺寸才稳定
            '--point-size': pointSizeOf(item) + 'px',
            // 拖动时在 1/zoom 的基础上再放大 8%：微小的「抓起来了」反馈。
            // 必须乘进同一个 transform，单独用 CSS 写 scale 会被内联样式覆盖
            transform: `scale(${(1 / zoom) * (isDraggingItem(item) ? 1.08 : 1)}) rotate(${Number(item.rotation) || 0}deg)`,
            borderColor: item.deviceVisual ? 'transparent' : pointTypeMeta(item.pointType).color
          }"
        >
          <!-- 绑了真实设备（source=ha）：状态由 DeviceVisual2D 负责（灯发光、窗帘遮挡、空调气流）。
               未绑设备（source=local）时**必须画用户选的图标** —— 本地状态虽然也有 on/亮度，
               但它不该把设计师挑的图标盖掉；状态用外圈光晕表达就够了。 -->
          <DeviceVisual2D
            v-if="item.deviceVisual && item.deviceVisual.source !== 'local'"
            :visual="item.deviceVisual"
          />
          <template v-else>
            <!-- 图标有两种来源：开源图标集（iconify 直渲）或用户上传的图片；都没有则回退通用图标 -->
            <Icon
              v-if="iconRefOf(item.iconKey)?.kind === 'iconify'"
              :icon="iconRefOf(item.iconKey)!.value"
              :size="14"
            />
            <img
              v-else-if="iconRefOf(item.iconKey)?.kind === 'url'"
              :src="iconRefOf(item.iconKey)!.value"
              class="point-img"
              alt=""
            />
            <el-icon v-else :size="13" :color="pointTypeMeta(item.pointType).color">
              <component :is="pointIcon(item.pointType)" />
            </el-icon>
          </template>
        </div>
      </div>
    </div>

    <div v-if="mode === 'draw-rect'" class="canvas-tip">按住左键拖出一个矩形作为房间轮廓，Esc 取消</div>
    <div v-else-if="mode === 'draw-polygon'" class="canvas-tip">
      依次点击顶点，双击或回车完成（至少 3 个点），Esc 取消
    </div>
    <div v-else-if="mode === 'draw-wall'" class="canvas-tip">
      连续点击落墙段，端点会自动吸附到已有墙角；双击结束，Esc 退出画墙
    </div>
    <div v-else-if="mode === 'draw-dimension'" class="canvas-tip">
      依次点击两点，落一条尺寸标注；双击标注可删除，Esc 退出
    </div>
    <div v-else-if="mode === 'place-ap'" class="canvas-tip">
      点击画布落点一个无线 AP；Esc 退出
    </div>
    <div class="zoom-badge">{{ Math.round(zoom * 100) }}%</div>

    <!-- 底图淡化：户型图自带的墙线是照片级的黑，矢量墙画在上面会被压住看不见。
         拉这个滑杆把底图淡下去，矢量墙（可调色/可调透明度）就浮出来了。 -->
    <div class="fade-panel" :class="{ 'is-open': fadeOpen }">
      <div class="fade-head" title="底图淡化：让矢量墙盖过底图自带的墙线" @click="fadeOpen = !fadeOpen">
        <Icon icon="ep:picture" :size="13" />
        <span>底图 {{ baseMapFade }}%</span>
      </div>
      <div v-if="fadeOpen" class="fade-body">
        <el-slider
          v-model="baseMapFade"
          :min="0"
          :max="90"
          :step="5"
          size="small"
          @change="saveFade"
        />
        <div class="fade-tip">
          底图墙线太黑时把它调淡；调到 60% 以上就只剩矢量墙
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
/**
 * 设计器画布（原生 DOM + SVG，不引 fabric/konva）
 *
 * 本组件只负责渲染：底图 + 房间轮廓 + 点位。
 * 所有指针交互（平移/缩放/拖动/绘制/拖放）都在 useCanvasPointer 里，
 * 坐标换算的唯一入口是 canvasMath.screenToImage（公式见该文件头部）。
 */
import { computed, nextTick, ref, watch } from 'vue'
import type { DesignerFloorplan, DesignerItem, DesignerRoom } from '@/api/saas/plan/designer'
import type { DimensionAnnotation } from './analysis/types'
import { roundCoord } from './canvasMath'
import { pointIcon, pointTypeMeta, ROOM_FILL, ROOM_FILL_SELECTED, ROOM_STROKE } from './constants'
import { drawHeatmap, drawNonCompliantFrames, formatDimension } from './analysisChart'
import { usePointIconMap } from './usePointIconMap'
import DeviceVisual2D from './DeviceVisual2D.vue'

// 点位图标解析：开源图标集（mdi:xxx）直渲，用户上传的图片走 <img>，都没有则回退通用图标
const { resolve: resolveIcon } = usePointIconMap()
const iconRefOf = (iconKey?: string | null) => resolveIcon(iconKey)

/** 点位显示尺寸：点位自己配了就用它，没配用默认 22px（与 CSS 变量默认值一致） */
const pointSizeOf = (item: { pointSize?: number }): number => {
  const size = Number(item.pointSize)
  return size >= 16 && size <= 64 ? size : 22
}
import { useCanvasPointer } from './useCanvasPointer'

const props = defineProps<{
  floorplan: DesignerFloorplan | null
  rooms: DesignerRoom[]
  items: DesignerItem[]
  /** 墙段（含门窗开口）；结构与后端 WallVO 一致 */
  walls?: any[]
  /** 画墙预览线（起点→鼠标），没在画墙时为 null */
  wallPreview?: { x1: number; y1: number; x2: number; y2: number } | null
  /** 当前锚点（连续画墙的起点） */
  wallAnchorPoint?: { x: number; y: number } | null
  /** 新墙的材质与厚度（工具栏当前选择） */
  wallMaterial?: string
  wallThickness?: number
  /** 当前楼层的户型图 id：ALL 模式下用来判断哪些墙属于「其他层」并调淡 */
  currentFloorplanId?: any
  selectedType: string | null
  selectedId: any
  mode: string
  zoom: number
  pan: { x: number; y: number }
  /** 热力叠加层（照度 / WiFi）；null = 不叠加 */
  heatmap?: { kind: 'illuminance' | 'wifi'; result: any } | null
  /** 尺寸标注（图像像素坐标） */
  dimensions?: DimensionAnnotation[]
  /** 断电/失效点位 id 集合：画布上置灰 */
  disabledIds?: any[]
  /** 比例尺（像素 / 米）：标注文案换算米用 */
  scaleRatio?: number | null
}>()

const emit = defineEmits<{
  (e: 'update:zoom', v: number): void
  (e: 'update:pan', v: { x: number; y: number }): void
  (e: 'select', v: { type: string; id: any }): void
  (e: 'select-wall', v: any): void
  (e: 'clear-select'): void
  (e: 'drop-point', v: { x: number; y: number; payload: any }): void
  (e: 'move-item', v: { item: DesignerItem; x: number; y: number }): void
  (e: 'move-room', v: { room: DesignerRoom; dx: number; dy: number }): void
  (e: 'shape-done', v: any): void
  /** 标定比例尺：画布上拉的线的像素长度 */
  (e: 'calibrate-done', pixelLen: number): void
  /** 画墙落下一段（坐标已是原图像素且已吸附） */
  (e: 'wall-segment', v: { x1: number; y1: number; x2: number; y2: number }): void
  (e: 'cancel-draw'): void
  (e: 'image-loaded', v: { width: number; height: number }): void
  /** 落一条尺寸标注（两点图像坐标） */
  (e: 'dimension-add', v: { x1: number; y1: number; x2: number; y2: number }): void
  (e: 'dimension-select', v: DimensionAnnotation): void
  (e: 'dimension-delete', v: DimensionAnnotation): void
  /** place-ap 模式：点击落点一个 AP */
  (e: 'place-ap', v: { x: number; y: number }): void
}>()

const viewportRef = ref<HTMLElement>()

/**
 * 底图淡化百分比（0~90）
 *
 * 为什么做成视图偏好而不是入库：它是「这双眼睛看得清不清」的问题，
 * 同一个人在不同户型上偏好也不同，跟方案数据无关，写进库只会污染业务表。
 * localStorage 足够，换设备就重新调一次。
 */
const FADE_KEY = 'saas:designer:baseMapFade'
const baseMapFade = ref(Number(localStorage.getItem(FADE_KEY)) || 0)
const fadeOpen = ref(false)
const saveFade = () => localStorage.setItem(FADE_KEY, String(baseMapFade.value))
const naturalSize = ref({ width: 0, height: 0 })

const imgW = computed(() => Number(props.floorplan?.imageWidth) || naturalSize.value.width || 1200)
const imgH = computed(() => Number(props.floorplan?.imageHeight) || naturalSize.value.height || 800)
const stageStyle = computed(() => ({
  width: imgW.value + 'px',
  height: imgH.value + 'px',
  // translate 在 scale 左边，配合 transform-origin:0 0 —— 公式成立的前提，别调换顺序
  transform: `translate(${props.pan.x}px, ${props.pan.y}px) scale(${props.zoom})`
}))
const strokeW = computed(() => 2 / props.zoom)

const placedItems = computed(() => props.items.filter((it) => it.posX != null && it.posY != null))

// ==================== 热力叠加层 ====================
const heatmapRef = ref<HTMLCanvasElement>()

const drawHeatmapOverlay = () => {
  const cv = heatmapRef.value
  if (!cv) return
  const ctx = cv.getContext('2d')
  if (!ctx) return
  ctx.clearRect(0, 0, cv.width, cv.height)
  const map = props.heatmap
  if (!map || !map.result) return
  const grid = map.result?.grid
  if (grid) {
    drawHeatmap(ctx, grid, map.kind, map.kind === 'wifi' ? -999 : -1)
  }
  if (map.kind === 'illuminance') {
    const failing = new Set(
      (map.result?.rooms || []).filter((r: any) => !r.pass).map((r: any) => String(r.roomId))
    )
    drawNonCompliantFrames(ctx, props.rooms, failing)
  }
}

watch(
  () => [props.heatmap, imgW.value, imgH.value],
  () => nextTick(drawHeatmapOverlay),
  { deep: true }
)

// ==================== 尺寸标注 / 置灰点位 ====================
const dimensionLabel = (dim: DimensionAnnotation) =>
  formatDimension(Math.hypot(dim.x2 - dim.x1, dim.y2 - dim.y1), props.scaleRatio)

const onDimensionDown = (e: MouseEvent, dim: DimensionAnnotation) => {
  e.stopPropagation()
  emit('dimension-select', dim)
}

const disabledIdSet = computed(() => new Set((props.disabledIds || []).map((id) => String(id))))
const isDisabled = (id: any) => disabledIdSet.value.has(String(id))

const {
  panDrag,
  itemDrag,
  roomDrag,
  draftRect,
  draftPoints,
  draftLine,
  onWheel,
  onViewportDown,
  onViewportMove,
  onDblClick,
  onItemDown,
  onRoomDown,
  onDragOver,
  onDrop,
  fit,
  zoomBy,
  wallAnchor,
  wallCursor,
  endWall,
  calibLine,
  dimAnchor,
  dimCursor
} = useCanvasPointer({
  viewport: () => viewportRef.value,
  imageSize: () => ({ width: imgW.value, height: imgH.value }),
  pan: () => props.pan,
  zoom: () => props.zoom,
  mode: () => props.mode,
  setPan: (p) => emit('update:pan', p),
  setZoom: (z) => emit('update:zoom', z),
  selectRoom: (room) => emit('select', { type: 'room', id: room.id }),
  selectItem: (item) => emit('select', { type: 'item', id: item.id }),
  clearSelect: () => emit('clear-select'),
  commitItem: (item, x, y) => emit('move-item', { item, x, y }),
  commitRoom: (room, dx, dy) => emit('move-room', { room, dx, dy }),
  shapeDone: (shape) => emit('shape-done', shape),
  cancelDraw: () => emit('cancel-draw'),
  dropPoint: (x, y, payload) => emit('drop-point', { x, y, payload }),
  // 画墙时用已有墙段端点做吸附源：不吸附的话相邻墙永远差几像素，遮挡计算会漏缝
  walls: () => props.walls || [],
  wallSegment: (seg) => emit('wall-segment', seg),
  calibrateDone: (pixelLen) => emit('calibrate-done', pixelLen),
  addDimension: (seg) => emit('dimension-add', seg),
  placeAp: (x, y) => emit('place-ap', { x, y })
})

const num = (v: any) => (v == null || v === '' ? 0 : Number(v))
const isRect = (room: DesignerRoom) => (room.shapeType ?? 1) === 1
/**
 * 墙体材质 → 颜色
 *
 * 用低饱和的灰阶系：墙是背景结构，颜色太跳会盖过房间和点位。
 * glass 例外（浅蓝半透明），因为它本来就该"透"。
 */
const WALL_MATERIAL_COLORS: Record<string, string> = {
  // 原来 drywall/concrete/rc 取的是 --el-text-color-* 系列（深灰到近黑），
  // 在白色户型图上像线框、压过房间与点位，用户原话「黑色墙体设计有问题」。
  // 改成低饱和暖灰系：墙是背景结构，靠明暗区分就够，不该抢主体。
  drywall: PALETTE['b8b4ac'],
  brick: PALETTE['b45309'],
  concrete: PALETTE['9ca3af'],
  rc: PALETTE['6b7280'],
  glass: PALETTE['7dd3fc'],
  low_e: PALETTE['38bdf8'],
  wood_door: PALETTE['a16207'],
  metal_door: PALETTE['94a3b8']
}

/** 材质建议色（用户没自定义颜色时用它） */
const materialColor = (material?: string) =>
  WALL_MATERIAL_COLORS[material || 'drywall'] || WALL_MATERIAL_COLORS.drywall

/**
 * 墙体实际颜色
 *
 * color 为空表示「跟随材质」；空串而不是 null 是有意的 ——
 * 后端 updateById 会跳过 null，「清回材质色」就永远存不进去。
 */
const wallColor = (wall: any) => {
  const c = (wall?.color || '').trim()
  return c || materialColor(wall?.material)
}

/**
 * 不透明度
 *
 * 两个来源相乘：墙自己的 opacity（用户调的）+ 「是否其他楼层」的系数。
 * ALL 模式下其他层的墙必须明显淡下去，否则两层墙叠在一张底图上分不清谁是谁 ——
 * 0.32 是试出来的：再淡就看不清有墙，再浓就会盖过当前层。
 */
const wallOpacity = (wall: any) => {
  const v = Number(wall?.opacity)
  const own = Number.isFinite(v) ? Math.min(1, Math.max(0, v)) : 1
  const otherFloor =
    props.currentFloorplanId != null &&
    wall?.floorplanId != null &&
    String(wall.floorplanId) !== String(props.currentFloorplanId)
  return otherFloor ? own * 0.32 : own
}

/** 画布显示厚度（图像像素）：跟着墙自己的 thicknessPx 走，不是写死 6 */
const wallWidth = (wall: any) => Math.min(40, Math.max(1, Number(wall?.thicknessPx) || 6))

/** 画墙预览线的颜色：跟着工具栏当前选的材质走 */
const draftWallColor = computed(() => materialColor(props.wallMaterial))

/** 门窗在墙上的落点：沿墙段按 offsetRatio 插值 */
const openingMark = (wall: any, op: any) => {
  const t = Math.min(1, Math.max(0, Number(op.offsetRatio ?? 0.5)))
  const x1 = num(wall.x1)
  const y1 = num(wall.y1)
  return {
    x: x1 + (num(wall.x2) - x1) * t,
    y: y1 + (num(wall.y2) - y1) * t
  }
}

/**
 * 点墙：交给父级选中（属性面板里据此显示材质/门窗）
 *
 * 只在 view 模式停住事件；画墙模式下必须让它冒泡到 viewport，
 * 否则从旧墙中间起笔会被 .stop 吃掉 —— 鼠标在墙上点半天不出新墙段。
 */
const onWallDown = (e: MouseEvent, wall: any) => {
  if (props.mode !== 'view') {
    return
  }
  e.stopPropagation()
  emit('select-wall', wall)
}

const isSelected = (type: string, id: any) =>
  props.selectedType === type && String(props.selectedId) === String(id)
const fillOf = (room: DesignerRoom) => (isSelected('room', room.id) ? ROOM_FILL_SELECTED : ROOM_FILL)
const strokeOf = (room: DesignerRoom) => (isSelected('room', room.id) ? PALETTE['312e81'] : ROOM_STROKE)

/** 拖动中的房间整体平移（画布内预览，松手才落库） */
const roomOffset = (room: DesignerRoom) =>
  roomDrag.value && String(roomDrag.value.room.id) === String(room.id)
    ? { dx: roomDrag.value.dx, dy: roomDrag.value.dy }
    : { dx: 0, dy: 0 }

const rectOf = (room: DesignerRoom) => {
  const o = roomOffset(room)
  return {
    x: roundCoord(num(room.rectX) + o.dx),
    y: roundCoord(num(room.rectY) + o.dy),
    w: roundCoord(num(room.rectW)),
    h: roundCoord(num(room.rectH))
  }
}

const polygonOf = (room: DesignerRoom) => {
  const o = roomOffset(room)
  return (room.polygon || [])
    .map((p) => `${roundCoord(num(p.x) + o.dx)},${roundCoord(num(p.y) + o.dy)}`)
    .join(' ')
}

const labelOf = (room: DesignerRoom) => {
  if (isRect(room)) {
    const r = rectOf(room)
    return { x: r.x + 6 / props.zoom, y: r.y + 16 / props.zoom }
  }
  const first = (room.polygon || [])[0]
  const o = roomOffset(room)
  return { x: num(first?.x) + o.dx + 6 / props.zoom, y: num(first?.y) + o.dy + 16 / props.zoom }
}

/** 拖动中的点位用拖拽态坐标，其余用库里的坐标 */
const pointPos = (item: DesignerItem) => {
  if (itemDrag.value && String(itemDrag.value.item.id) === String(item.id)) {
    return { x: itemDrag.value.x, y: itemDrag.value.y }
  }
  return { x: num(item.posX), y: num(item.posY) }
}

/** 拖动态：只给被按住且已越过阈值的点位加类，单击选中不会触发放大 */
const isDraggingItem = (item: DesignerItem) =>
  !!itemDrag.value &&
  itemDrag.value.moved &&
  String(itemDrag.value.item.id) === String(item.id)

const onImgLoad = (e: Event) => {
  const img = e.target as HTMLImageElement
  naturalSize.value = { width: img.naturalWidth, height: img.naturalHeight }
  if (!props.floorplan?.imageWidth || !props.floorplan?.imageHeight) {
    emit('image-loaded', { width: img.naturalWidth, height: img.naturalHeight })
    // 尺寸是刚测出来的：加载前按 1200×800 占位算的缩放已经不准，重新适应一次
    nextTick(() => fit())
  }
}

defineExpose({ fit, zoomBy, wallAnchor, wallCursor, endWall })
</script>

<style lang="scss" scoped>
.canvas-viewport {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background-color: var(--color-palette-eef0f4);
  background-image: radial-gradient(var(--color-palette-d7dae2) 1px, transparent 1px);
  background-size: 16px 16px;
  cursor: grab;
  /* 拖拽时不能选中文字，否则一拖就是一屏蓝色 */
  user-select: none;
  -webkit-user-select: none;
}

.canvas-viewport.is-grabbing {
  cursor: grabbing;
}

.canvas-viewport.is-drawing {
  cursor: crosshair;
}

.canvas-stage {
  position: absolute;
  top: 0;
  left: 0;
  transform-origin: 0 0;
  will-change: transform;
  box-shadow: 0 2px 16px rgb(28 27 46 / 12%);
}

.floor-img {
  display: block;
  background: var(--color-palette-ffffff);
  -webkit-user-drag: none;
}

.wall-layer {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

/* 热力叠加层：铺满底图，不拦截鼠标事件（平移/选点仍走下层） */
.heatmap-overlay {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.dimension-layer {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.dim-line {
  pointer-events: stroke;
  cursor: pointer;

  line {
    stroke: var(--color-palette-2563eb);
    stroke-width: 1.5;
  }

  circle {
    fill: var(--color-palette-2563eb);
  }

  text {
    fill: var(--color-palette-17407f);
    pointer-events: none;
  }

  &.is-selected line {
    stroke: var(--color-palette-dc2626);
  }

  &.is-selected circle {
    fill: var(--color-palette-dc2626);
  }
}

.dim-preview line {
  stroke: var(--color-palette-2563eb);
  stroke-width: 1.5;
  pointer-events: none;
}

/* 只有线条本身接收事件，空白处仍可平移画布 */
.wall-seg {
  pointer-events: stroke;
  cursor: pointer;
  transition: stroke-width 160ms ease-out;
}

.wall-seg:hover {
  stroke-width: 8;
}

.wall-seg.is-selected {
  stroke: var(--el-color-primary);
}

.room-layer {
  position: absolute;
  top: 0;
  left: 0;
  pointer-events: none;
}

.room-shape {
  pointer-events: auto;
  cursor: move;
  transition: fill 0.12s ease;
}

.room-label {
  fill: var(--color-palette-312e81);
  pointer-events: none;
  font-weight: 500;
}

.canvas-point {
  position: absolute;
  width: 0;
  height: 0;
  cursor: move;
}

/* 拖动中：提到最上层，压住相邻点位；光标改成抓取态 */
.canvas-point.is-dragging {
  z-index: 30;
  cursor: grabbing;
}

/* 拖动时不要过渡：0.12s 的延迟会让点位「黏」在光标后面，跟手性变差 */
.canvas-point.is-dragging .point-inner {
  transition: none;
  box-shadow: 0 6px 16px rgb(33 87 172 / 32%);
}

.point-inner {
  /* 尺寸由点位自己的 pointSize 决定，默认 22px；用 calc 让居中不依赖固定值 */
  --point-size: 22px;
  position: absolute;
  left: calc(var(--point-size) / -2);
  top: calc(var(--point-size) / -2);
  display: flex;
  align-items: center;
  justify-content: center;
  width: var(--point-size);
  height: var(--point-size);
  background: var(--color-palette-ffffff);
  border: 2px solid var(--accent-text);
  border-radius: 50%;
  box-shadow: 0 1px 4px rgb(28 27 46 / 20%);
  transform-origin: center center;

  /*
   * 命中区扩到 40×40，可见圆仍是 --point-size（22px）。
   * 与演示页 ViewerStage 的 .vpoint-inner::before 同一口径：
   * 触屏上 22px 的圆点按不准，而放大可见圆会让密集点位互相压住。
   */
  &::before {
    content: '';
    position: absolute;
    top: 50%;
    left: 50%;
    width: 40px;
    height: 40px;
    border-radius: 50%;
    transform: translate(-50%, -50%);
  }
}

/* 本地虚拟设备开着：外圈主色光晕。不用动效是因为 2D 平面图里一堆点同时动会很吵 */
.canvas-point.is-on .point-inner {
  box-shadow:
    0 0 0 3px rgb(33 87 172 / 18%),
    0 1px 6px rgb(33 87 172 / 24%);
}

/* 断电/失效点位：置灰降饱和，不再参与点亮视觉 */
.canvas-point.is-disabled .point-inner {
  filter: grayscale(1);
  opacity: 0.45;
}

.canvas-point.is-selected .point-inner {
  box-shadow: 0 0 0 3px rgb(33 87 172 / 32%);
}

/* 图标库里的自定义图标：填满圆形容器，object-fit 保证非正方形图也不变形 */
.point-img {
  width: 16px;
  height: 16px;
  object-fit: contain;
  pointer-events: none;
  user-select: none;
}

.canvas-point:hover .point-inner {
  box-shadow: 0 0 0 3px rgb(33 87 172 / 20%);
}

.canvas-tip {
  position: absolute;
  left: 50%;
  top: 12px;
  transform: translateX(-50%);
  padding: 8px 12px;
  font-size: 12px;
  color: var(--color-palette-312e81);
  background: rgb(255 255 255 / 92%);
  border: 1px solid var(--color-palette-c7d2fe);
  border-radius: 12px;
  pointer-events: none;
}

.fade-panel {
  position: absolute;
  left: 12px;
  bottom: 12px;
  min-width: 118px;
  padding: 4px 8px;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-6b7280));
  background: rgb(255 255 255 / 92%);
  border: 1px solid var(--border-color, var(--color-palette-ebeef5));
  border-radius: 8px;
  box-shadow: 0 2px 8px rgb(28 27 46 / 8%);
}

.fade-head {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  user-select: none;
}

.fade-body {
  padding-top: 4px;
}

.fade-tip {
  font-size: 10px;
  line-height: 1.4;
  color: var(--text-secondary, var(--color-palette-9aa0ab));
}

.zoom-badge {
  position: absolute;
  right: 12px;
  bottom: 12px;
  padding: 4px 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-6b7280));
  background: rgb(255 255 255 / 90%);
  border-radius: 8px;
  pointer-events: none;
}

.canvas-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  cursor: default;
}
</style>
