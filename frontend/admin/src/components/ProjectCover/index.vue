<template>
  <div
    class="project-cover"
    :class="`is-${variant}`"
    :style="height ? { height } : undefined"
    role="img"
    :aria-label="`${name} 封面`"
  >
    <img
      v-if="coverUrl && !imgError"
      :src="coverUrl"
      class="project-cover__img"
      :alt="name"
      @error="imgError = true"
    />
    <!-- 无真实缩略资源：程序化品牌线稿 SVG，按 projectId / 名称确定性生成，不含外部图片与文字水印 -->
    <svg
      v-else
      class="project-cover__art"
      viewBox="0 0 200 120"
      preserveAspectRatio="xMidYMid slice"
      aria-hidden="true"
    >
      <rect width="200" height="120" :fill="bgColor" />
      <circle :cx="sun.x" :cy="sun.y" r="14" :fill="lineColor" opacity="0.16" />
      <g :stroke="lineColor" stroke-width="1.6" fill="none" stroke-linejoin="round" stroke-linecap="round">
        <rect :x="b1.x" :y="b1.y" :width="b1.w" :height="b1.h" rx="2" />
        <rect :x="b2.x" :y="b2.y" :width="b2.w" :height="b2.h" rx="2" />
        <rect :x="b3.x" :y="b3.y" :width="b3.w" :height="b3.h" rx="2" />
        <line :x1="b1.x + 6" :y1="b1.y + 18" :x2="b1.x + b1.w - 6" :y2="b1.y + 18" />
        <line :x1="b2.x + 6" :y1="b2.y + 18" :x2="b2.x + b2.w - 6" :y2="b2.y + 18" />
        <line :x1="b3.x + 6" :y1="b3.y + 18" :x2="b3.x + b3.w - 6" :y2="b3.y + 18" />
        <line :x1="b1.x" y1="104" :x2="b3.x + b3.w" y2="104" />
      </g>
      <g :fill="lineColor" opacity="0.55">
        <rect :x="b1.x + 8" :y="b1.y + 30" width="5" height="5" rx="1" />
        <rect :x="b1.x + b1.w - 13" :y="b1.y + 30" width="5" height="5" rx="1" />
        <rect :x="b2.x + 8" :y="b2.y + 30" width="5" height="5" rx="1" />
        <rect :x="b3.x + 8" :y="b3.y + 30" width="5" height="5" rx="1" />
      </g>
    </svg>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, ref } from 'vue'

/**
 * 项目封面
 *
 * 契约（B 拥有，C 只读引用，勿改 props）：
 *   name      项目名（无障碍标签用，不上封面）
 *   projectId 项目编号 / 名称，用于确定性线稿选形
 *   coverUrl  真实缩略图地址；为空或加载失败时退回程序化线稿
 *   variant   hero 主卡大封面 / card 列表小封面
 *   height    封面高度（CSS 值），不传走组件默认
 *
 * 线稿全部由 SVG 程序化生成：温暖中性底 + 品牌蓝建筑线条，按 projectId/名称哈希
 * 选 3 种天际线布局之一；不接外部图库、不放第三方品牌素材与文字水印。
 */
const props = withDefaults(
  defineProps<{
    name: string
    projectId?: number | string
    coverUrl?: string
    variant?: 'hero' | 'card'
    height?: string
  }>(),
  {
    variant: 'card',
    coverUrl: undefined,
    projectId: undefined,
    height: undefined
  }
)

const imgError = ref(false)

const brand = `var(--symi-brand, ${PALETTE['2157ac']})`
const bg = `var(--symi-surface-2, ${PALETTE['faf7f1']})`

const lineColor = brand
const bgColor = bg

/** 确定性哈希：同一项目每次渲染同一种线稿布局 */
const seed = computed(() => {
  const s = String(props.projectId ?? props.name ?? '')
  let h = 0
  for (let i = 0; i < s.length; i++) {
    h = (h * 31 + s.charCodeAt(i)) >>> 0
  }
  return h
})

const layout = computed(() => {
  const v = seed.value % 3
  // 三种建筑天际线：左高 / 中高 / 错落
  const skylines = [
    [
      { x: 18, y: 44, w: 44, h: 60 },
      { x: 74, y: 60, w: 38, h: 44 },
      { x: 126, y: 36, w: 52, h: 68 }
    ],
    [
      { x: 22, y: 58, w: 40, h: 46 },
      { x: 76, y: 38, w: 46, h: 66 },
      { x: 134, y: 52, w: 44, h: 52 }
    ],
    [
      { x: 16, y: 38, w: 40, h: 66 },
      { x: 68, y: 56, w: 48, h: 48 },
      { x: 128, y: 46, w: 44, h: 58 }
    ]
  ]
  return skylines[v]
})

const b1 = computed(() => layout.value[0])
const b2 = computed(() => layout.value[1])
const b3 = computed(() => layout.value[2])

const sun = computed(() => {
  const v = seed.value % 2
  return v === 0 ? { x: 150, y: 28 } : { x: 46, y: 26 }
})
</script>

<style lang="scss" scoped>
.project-cover {
  position: relative;
  width: 100%;
  overflow: hidden;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: var(--symi-radius, 14px);

  &.is-hero {
    height: 168px;
  }

  &.is-card {
    height: 96px;
  }

  &__img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
  }

  &__art {
    width: 100%;
    height: 100%;
    display: block;
  }
}
</style>
