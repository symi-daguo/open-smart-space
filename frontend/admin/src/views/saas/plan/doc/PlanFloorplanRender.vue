<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    户型渲染图（正面视角 · 装修平面彩图）

    <p>画法以装修公司出的户型图为基准，不是施工线稿，也不是示意图：
    <ul>
      <li><b>墙体是纯黑实心块</b> —— 这是户型图最核心的视觉语言，
      换成白墙或细线立刻变成「示意图」；</li>
      <li>地板按功能区三档配色：卧室暖木（竖板缝）/ 客餐厅米黄砖 / 厨卫阳台浅灰砖；</li>
      <li>家具是俯视符号：床（白架 + 深棕床尾 + 枕头）、L 沙发（分块）、茶几 + 地毯、
      圆桌 + 四椅、L 台面 + 灶、马桶 + 台盆、衣柜、绿植。</li>
    </ul>

    <p><b>为什么不用 3D / 文生图</b>：3D 要 WebGL，无头打印环境没有 GPU
    （实测 WEBGL UNAVAILABLE），PDF 里会是空白；文生图没有 ControlNet，
    房间位置对不上，点位会落到墙外。SVG 矢量、能打印、结构 100% 等于方案。

    <p>viewBox 自动裁到房间包围盒 —— 不裁的话房间只占图幅中间一块，
    右下一大片底色，等于没填满。
  -->
  <div class="pfr" :class="{ 'is-dark': palette.dark }">
    <svg
      v-if="hasRooms"
      class="pfr__svg"
      :viewBox="`${bounds.x} ${bounds.y} ${bounds.w} ${bounds.h}`"
      :width="bounds.w"
      :height="bounds.h"
      preserveAspectRatio="xMidYMid meet"
      role="img"
      aria-label="户型平面图"
    >
      <defs>
        <!-- 木地板：竖向板缝（基准图就是竖的） -->
        <pattern :id="woodId" patternUnits="userSpaceOnUse" width="30" height="30">
          <rect width="30" height="30" :fill="palette.floorWood" />
          <line x1="14" y1="0" x2="14" y2="30" :stroke="palette.grainWood" stroke-width="1.4" />
        </pattern>
        <!-- 米黄地砖：极淡方格 -->
        <pattern :id="tileWarmId" patternUnits="userSpaceOnUse" width="52" height="52">
          <rect width="52" height="52" :fill="palette.floorTile" />
          <path d="M52 0H0V52" fill="none" :stroke="palette.grainTile" stroke-width="1.1" />
        </pattern>
        <!-- 浅灰砖：方格砖缝 -->
        <pattern :id="tileGreyId" patternUnits="userSpaceOnUse" width="34" height="34">
          <rect width="34" height="34" :fill="palette.floorGrey" />
          <path d="M34 0H0V34" fill="none" :stroke="palette.grainGrey" stroke-width="1.3" />
        </pattern>
        <radialGradient :id="glowId" cx="50%" cy="42%" r="68%">
          <stop offset="0%" :stop-color="palette.accent" stop-opacity="0.14" />
          <stop offset="100%" :stop-color="palette.accent" stop-opacity="0" />
        </radialGradient>
      </defs>

      <!--
        墙体层：每个房间外扩 wallT 填纯黑，相邻两个的外扩矩形连成一道墙，
        最外圈自然形成外墙 —— 这是「像户型图」的关键一笔。
      -->
      <g :fill="palette.wall">
        <rect
          v-for="room in rooms"
          :key="`w-${room.id}`"
          :x="num(room.rectX) - wallT"
          :y="num(room.rectY) - wallT"
          :width="num(room.rectW) + wallT * 2"
          :height="num(room.rectH) + wallT * 2"
        />
      </g>

      <!-- 房间：地板材质 + 家具 + 标签 -->
      <g v-for="room in rooms" :key="room.id">
        <rect
          :x="num(room.rectX)"
          :y="num(room.rectY)"
          :width="num(room.rectW)"
          :height="num(room.rectH)"
          :fill="`url(#${floorPattern(room)})`"
        />

        <FloorplanFurniture
          :kind="kindOf(room)"
          :cx="num(room.rectX) + num(room.rectW) / 2"
          :cy="num(room.rectY) + num(room.rectH) / 2"
          :w="num(room.rectW)"
          :h="num(room.rectH)"
          :furniture="palette.furniture"
          :furniture-soft="palette.furnitureSoft"
          :furniture-deep="palette.furnitureDeep"
          :wood="palette.wood"
          :plant="palette.plant"
        />

        <rect
          v-if="palette.dark"
          :x="num(room.rectX)"
          :y="num(room.rectY)"
          :width="num(room.rectW)"
          :height="num(room.rectH)"
          :fill="`url(#${glowId})`"
        />

        <!--
          标签：房间名 + 面积，压在房间**底部内侧**

          原来放房间正中，结果和家具打架 —— 床、沙发、餐桌都画在房间中心，
          「主卧 16.2㎡」被床压掉一半，客户认不出这间是主卧。
          家具几乎都占中心区域，底部内侧通常是空的（床尾/沙发前），
          加上白描边（paint-order: stroke）就压得住地板纹理。
          x 也偏到 72%：灯和开关沿房间中线排（点位就在中线上），
          标签放正中会被点位压住 —— 实测「主卧 16.2㎡」正好被中间那盏筒灯压掉一半。
        -->
        <text
          :x="num(room.rectX) + num(room.rectW) * 0.72"
          :y="num(room.rectY) + num(room.rectH) - labelSize * 1.35"
          text-anchor="middle"
          :fill="palette.label"
          :stroke="palette.labelHalo"
          stroke-width="4"
          paint-order="stroke"
          :font-size="labelSize"
          font-weight="700"
        >
          {{ room.name }}
        </text>
        <text
          v-if="room.areaSqm"
          :x="num(room.rectX) + num(room.rectW) * 0.72"
          :y="num(room.rectY) + num(room.rectH) - labelSize * 0.15"
          text-anchor="middle"
          :fill="palette.labelDim"
          :stroke="palette.labelHalo"
          stroke-width="3.5"
          paint-order="stroke"
          :font-size="Math.round(labelSize * 0.8)"
        >
          {{ formatArea(room.areaSqm) }}㎡
        </text>
      </g>

      <!-- 点位：小圆点带白边。客户图里不画，但我们的方案要标出来才叫「设计」 -->
      <circle
        v-for="(item, i) in showPoints ? placedItems : []"
        :key="item.id || i"
        :cx="item.x"
        :cy="item.y"
        :r="pointR"
        :fill="palette.accent"
        stroke="var(--color-palette-ffffff)"
        stroke-width="1.5"
      />
    </svg>

    <img v-else-if="imageUrl" class="pfr__raw" :src="imageUrl" alt="户型图" />
    <p v-else class="pfr__empty">这个方案还没有户型图</p>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed } from 'vue'
import { assetUrl } from '@/utils/assetUrl'
import { computeBounds } from './floorplanBounds'
import FloorplanFurniture from './FloorplanFurniture.vue'

defineOptions({ name: 'PlanFloorplanRender' })

const props = withDefaults(
  defineProps<{
    floorplan?: any
    rooms?: any[]
    items?: any[]
    /** 册子主题；不传按浅色渲染 */
    theme?: any
    showPoints?: boolean
  }>(),
  { showPoints: false }
)

const num = (v: any) => (v == null || v === '' ? 0 : Number(v))

const boxW = computed(() => num(props.floorplan?.imageWidth) || 1200)
const boxH = computed(() => num(props.floorplan?.imageHeight) || 800)
const imageUrl = computed(() => assetUrl(props.floorplan?.imageUrl))

const rooms = computed(() =>
  (props.rooms || []).filter((r) => num(r.rectW) > 0 && num(r.rectH) > 0)
)
const hasRooms = computed(() => rooms.value.length > 0)

const placedItems = computed(() =>
  (props.items || [])
    .map((it) => ({ id: it.id ?? it.no, x: it.posX ?? it.x, y: it.posY ?? it.y }))
    .filter((it) => it.x != null && it.y != null)
)

/**
 * 可视范围：交给 floorplanBounds 算
 *
 * 必须和点位层用**同一个函数** —— 这里裁到房间包围盒，点位层也要按它换算百分比，
 * 否则点位会整体偏移（裁掉的边距越大，偏得越多）。
 */
const bounds = computed(() => computeBounds(rooms.value, boxW.value, boxH.value))

/** 墙厚：基准图里约短边的 1/80 */
const wallT = computed(() => Math.max(6, Math.round(Math.min(bounds.value.w, bounds.value.h) / 80)))

const labelSize = computed(() => {
  const base = Math.min(bounds.value.w, bounds.value.h) / 34
  return Math.max(14, Math.min(30, Math.round(base)))
})
const pointR = computed(() =>
  Math.max(4, Math.round(Math.min(bounds.value.w, bounds.value.h) / 95))
)

const formatArea = (v: any) => String(Number(Number(v).toFixed(1)))

/**
 * 两套主题配色
 *
 * 浅色直接照装修公司户型图的配色：黑墙 + 暖木 + 米黄砖 + 浅灰砖。
 * 深色不是反相 —— 反相出来地板发灰发青像水泥地；这里保留色相只压暗明度。
 */
const PALETTES = {
  light: {
    dark: false,
    wall: PALETTE['1f1f1f'],
    floorWood: PALETTE['e8b76b'],
    grainWood: PALETTE['d19a4f'],
    floorTile: PALETTE['f5ebc8'],
    grainTile: PALETTE['e7dab2'],
    floorGrey: PALETTE['dce3e5'],
    grainGrey: PALETTE['c5cfd2'],
    label: PALETTE['2e2e2e'],
    labelDim: PALETTE['6e6e6e'],
    labelHalo: PALETTE['ffffff'],
    furniture: PALETTE['ffffff'],
    furnitureSoft: PALETTE['ede7dc'],
    furnitureDeep: PALETTE['7a5a3c'],
    wood: PALETTE['c89b6a'],
    plant: PALETTE['7fb069'],
    accent: PALETTE['2f6f4e']
  },
  dark: {
    dark: true,
    wall: PALETTE['33333a'],
    floorWood: PALETTE['4a3a22'],
    grainWood: PALETTE['5c4829'],
    floorTile: PALETTE['3b3628'],
    grainTile: PALETTE['4a4433'],
    floorGrey: PALETTE['2c3236'],
    grainGrey: PALETTE['3a4247'],
    label: PALETTE['efeadf'],
    labelDim: PALETTE['a39c90'],
    labelHalo: PALETTE['08090b'],
    furniture: PALETTE['5a5a62'],
    furnitureSoft: PALETTE['43434a'],
    furnitureDeep: PALETTE['8a6a48'],
    wood: PALETTE['8a6a48'],
    plant: PALETTE['4e7a46'],
    accent: PALETTE['7fb3ff']
  }
}

const palette = computed(() => {
  const p = PALETTES[props.theme?.dark ? 'dark' : 'light']
  return { ...p, accent: props.theme?.accent || p.accent, dark: Boolean(props.theme?.dark) }
})

/**
 * 房间用途 → 地板
 *
 * 三档是户型图的通行约定：暖木是卧室、米黄是客餐厅、浅灰是厨卫阳台。
 * 全部同色就分不出功能区，客户第一眼也认不出哪块是卧室。
 */
const WOOD = /主卧|次卧|卧室|儿童|书房|衣帽|榻榻米/
const GREY = /卫|浴|厨|阳台|露台/

const floorPattern = (room: any) => {
  const name = String(room?.name || '')
  if (WOOD.test(name)) {
    return woodId
  }
  if (GREY.test(name)) {
    return tileGreyId
  }
  return tileWarmId
}

const KIND_TABLE: Array<[RegExp, string]> = [
  [/客厅|起居/, 'living'],
  [/主卧|次卧|卧室|儿童|榻榻米/, 'bed'],
  [/餐厅/, 'dining'],
  [/厨房|餐厨/, 'kitchen'],
  [/卫|浴|洗手/, 'bath'],
  [/书房|工作/, 'study'],
  [/阳台|露台/, 'balcony'],
  [/衣帽|衣柜/, 'closet']
]

const kindOf = (room: any) => {
  const name = String(room?.name || '')
  for (const [pattern, kind] of KIND_TABLE) {
    if (pattern.test(name)) {
      return kind
    }
  }
  return 'other'
}

const uid = Math.random().toString(36).slice(2, 8)
const woodId = `pfr-wood-${uid}`
const tileWarmId = `pfr-tilew-${uid}`
const tileGreyId = `pfr-tileg-${uid}`
const glowId = `pfr-glow-${uid}`
</script>

<style scoped>
.pfr {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: var(--color-palette-ffffff);
  border-radius: 8px;

  &.is-dark {
    background: var(--color-palette-08090b);
  }
}

.pfr__svg,
.pfr__raw {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.pfr__empty {
  margin: 0;
  font-size: 12px;
  color: var(--text-placeholder);
}
</style>
