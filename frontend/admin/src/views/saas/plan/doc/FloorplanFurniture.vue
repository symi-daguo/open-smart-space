<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    房间里的一组家具（俯视符号）

    <p>照装修公司户型图的画法：床是「白床架 + 深棕床尾 + 两只枕头」，
    沙发是「靠背 / 座垫 / 扶手分块」，厨房是「L 台面 + 灶 + 水槽」。
    这些是行业通行的俯视符号 —— 客户扫一眼就知道哪间是卧室。

    <p>只用 SVG 几何、不引模型库：矢量打印清楚，颜色只吃 props，跟着主题走。
  -->
  <g>
    <!-- 客厅：地毯 + L 沙发 + 茶几 + 边几 -->
    <template v-if="kind === 'living'">
      <rect :x="cx - w * 0.3" :y="cy - h * 0.22" :width="w * 0.6" :height="h * 0.5" rx="6" :fill="furnitureSoft" opacity="0.55" />
      <!-- 沙发：靠背（外圈）+ 座垫（内圈）+ 两扶手 -->
      <rect :x="cx + w * 0.06" :y="cy - h * 0.26" :width="w * 0.26" :height="h * 0.52" rx="8" :fill="furniture" />
      <rect :x="cx + w * 0.1" :y="cy - h * 0.21" :width="w * 0.18" :height="h * 0.42" rx="6" :fill="furnitureSoft" />
      <rect :x="cx - w * 0.08" :y="cy + h * 0.1" :width="w * 0.16" :height="h * 0.14" rx="5" :fill="furniture" />
      <rect :x="cx - w * 0.22" :y="cy - h * 0.12" :width="w * 0.2" :height="h * 0.2" rx="5" :fill="furniture" />
      <!-- 茶几 -->
      <rect :x="cx - w * 0.02" :y="cy - h * 0.08" :width="w * 0.16" :height="h * 0.16" rx="4" :fill="wood" />
      <rect :x="cx + w * 0.02" :y="cy - h * 0.02" :width="w * 0.06" :height="h * 0.05" rx="2" :fill="furniture" />
      <!-- 绿植：客厅角上一点绿，画面立刻活 -->
      <circle :cx="cx + w * 0.3" :cy="cy - h * 0.3" :r="Math.min(w, h) * 0.05" :fill="plant" />
    </template>

    <!-- 卧室：床架 + 床尾深棕条 + 两枕头 + 床头柜 -->
    <template v-else-if="kind === 'bed'">
      <rect :x="cx - w * 0.3" :y="cy - h * 0.28" :width="w * 0.46" :height="h * 0.42" rx="5" :fill="furniture" />
      <rect :x="cx - w * 0.3" :y="cy + h * 0.04" :width="w * 0.46" :height="h * 0.14" rx="4" :fill="furnitureDeep" />
      <rect :x="cx - w * 0.25" :y="cy - h * 0.24" :width="w * 0.14" :height="h * 0.08" rx="4" :fill="furnitureSoft" />
      <rect :x="cx - w * 0.05" :y="cy - h * 0.24" :width="w * 0.14" :height="h * 0.08" rx="4" :fill="furnitureSoft" />
      <circle :cx="cx - w * 0.18" :cy="cy - h * 0.2" :r="Math.min(w, h) * 0.022" :fill="furnitureDeep" />
      <circle :cx="cx + w * 0.02" :cy="cy - h * 0.2" :r="Math.min(w, h) * 0.022" :fill="furnitureDeep" />
      <rect :x="cx + w * 0.28" :y="cy - h * 0.24" :width="w * 0.1" :height="h * 0.1" rx="3" :fill="wood" />
    </template>

    <!-- 餐厅：深色圆桌 + 四把带靠背的椅 -->
    <template v-else-if="kind === 'dining'">
      <circle :cx="cx" :cy="cy" :r="Math.min(w, h) * 0.14" :fill="furnitureDeep" />
      <rect :x="cx - w * 0.06" :y="cy - h * 0.05" :width="w * 0.12" :height="h * 0.1" rx="3" :fill="furniture" />
      <g v-for="(p, i) in SEATS" :key="i">
        <rect
          :x="cx + p[0] * Math.min(w, h) * 0.26 - Math.min(w, h) * 0.05"
          :y="cy + p[1] * Math.min(w, h) * 0.26 - Math.min(w, h) * 0.045"
          :width="Math.min(w, h) * 0.1"
          :height="Math.min(w, h) * 0.09"
          rx="3"
          :fill="furniture"
        />
        <rect
          :x="cx + p[0] * Math.min(w, h) * 0.34 - Math.min(w, h) * 0.05"
          :y="cy + p[1] * Math.min(w, h) * 0.34 - Math.min(w, h) * 0.02"
          :width="Math.min(w, h) * 0.1"
          :height="Math.min(w, h) * 0.04"
          rx="2"
          :fill="furnitureDeep"
        />
      </g>
    </template>

    <!-- 厨房：L 型台面 + 灶（双圈）+ 水槽 -->
    <template v-else-if="kind === 'kitchen'">
      <rect :x="cx - w * 0.4" :y="cy - h * 0.36" :width="w * 0.58" :height="h * 0.18" rx="3" :fill="furniture" />
      <rect :x="cx + w * 0.22" :y="cy - h * 0.36" :width="w * 0.18" :height="h * 0.72" rx="3" :fill="furniture" />
      <circle :cx="cx - w * 0.18" :cy="cy - h * 0.27" :r="Math.min(w, h) * 0.055" :fill="furnitureDeep" />
      <circle :cx="cx - w * 0.18" :cy="cy - h * 0.27" :r="Math.min(w, h) * 0.03" :fill="furniture" />
      <rect :x="cx + w * 0.02" :y="cy - h * 0.32" :width="w * 0.16" :height="h * 0.1" rx="3" :fill="furnitureSoft" />
    </template>

    <!-- 卫生间：马桶 + 台盆 + 淋浴角 -->
    <template v-else-if="kind === 'bath'">
      <rect :x="cx - w * 0.38" :y="cy - h * 0.36" :width="w * 0.26" :height="h * 0.14" rx="4" :fill="furniture" />
      <circle :cx="cx - w * 0.25" :cy="cy - h * 0.29" :r="Math.min(w, h) * 0.045" :fill="furnitureSoft" />
      <rect :x="cx - w * 0.12" :y="cy + h * 0.06" :width="w * 0.2" :height="h * 0.24" rx="8" :fill="furniture" />
      <circle :cx="cx - w * 0.02" :cy="cy + h * 0.18" :r="Math.min(w, h) * 0.05" :fill="furnitureSoft" />
      <path
        :d="`M${cx + w * 0.4} ${cy + h * 0.38} L${cx + w * 0.4} ${cy + h * 0.04} A ${w * 0.36} ${h * 0.34} 0 0 0 ${cx + w * 0.06} ${cy + h * 0.38} Z`"
        :fill="furnitureSoft"
        opacity="0.65"
      />
    </template>

    <!-- 书房：书桌 + 椅 + 书架 -->
    <template v-else-if="kind === 'study'">
      <rect :x="cx - w * 0.32" :y="cy - h * 0.32" :width="w * 0.64" :height="h * 0.12" rx="3" :fill="wood" />
      <circle :cx="cx" :cy="cy - h * 0.06" :r="Math.min(w, h) * 0.07" :fill="furniture" />
      <rect :x="cx - w * 0.38" :y="cy + h * 0.22" :width="w * 0.76" :height="h * 0.12" rx="3" :fill="furnitureDeep" />
    </template>

    <!-- 阳台：绿植 + 晾晒区 -->
    <template v-else-if="kind === 'balcony'">
      <circle :cx="cx - w * 0.28" :cy="cy + h * 0.26" :r="Math.min(w, h) * 0.09" :fill="plant" />
      <circle :cx="cx + w * 0.3" :cy="cy - h * 0.24" :r="Math.min(w, h) * 0.07" :fill="plant" />
      <rect :x="cx - w * 0.18" :y="cy - h * 0.06" :width="w * 0.36" :height="h * 0.12" rx="3" :fill="furnitureSoft" />
    </template>

    <!-- 衣帽间：衣柜（贴墙）+ 换鞋凳 -->
    <template v-else-if="kind === 'closet'">
      <rect :x="cx - w * 0.42" :y="cy - h * 0.36" :width="w * 0.3" :height="h * 0.72" rx="3" :fill="furnitureDeep" />
      <line :x1="cx - w * 0.27" :y1="cy - h * 0.36" :x2="cx - w * 0.27" :y2="cy + h * 0.36" :stroke="furniture" stroke-width="1.5" />
      <rect :x="cx + w * 0.1" :y="cy - h * 0.1" :width="w * 0.28" :height="h * 0.2" rx="3" :fill="wood" />
    </template>

    <!-- 玄关/其它：柜体 + 换鞋凳 -->
    <template v-else>
      <rect :x="cx - w * 0.34" :y="cy - h * 0.3" :width="w * 0.68" :height="h * 0.16" rx="3" :fill="furnitureDeep" />
      <rect :x="cx - w * 0.16" :y="cy + h * 0.06" :width="w * 0.32" :height="h * 0.12" rx="4" :fill="furniture" />
    </template>
  </g>
</template>

<script setup lang="ts">
defineOptions({ name: 'FloorplanFurniture' })

defineProps<{
  /** 房间类型：living / bed / dining / kitchen / bath / study / balcony / closet / other */
  kind: string
  cx: number
  cy: number
  w: number
  h: number
  /** 家具白件（床架、沙发、台盆） */
  furniture: string
  /** 浅部（座垫、枕头、地毯） */
  furnitureSoft: string
  /** 深部（床尾、餐桌、衣柜） */
  furnitureDeep: string
  /** 木色（茶几、书桌） */
  wood: string
  /** 绿植 */
  plant: string
}>()

/** 餐厅四个椅位的单位向量 */
const SEATS: Array<[number, number]> = [
  [-1, 0],
  [1, 0],
  [0, -1],
  [0, 1]
]
</script>
