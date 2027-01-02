<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-if="floorplans.length > 1" class="floor-switcher">
    <div
      v-for="f in sorted"
      :key="f.id"
      class="floor-tab"
      :class="{ 'is-active': !showAll && String(f.id) === String(activeId) }"
      :title="f.name || `第 ${f.floorIndex || 1} 层`"
      @click="pick(f.id)"
    >
      {{ shortLabel(f) }}
    </div>
    <!-- 全部：把各层墙段叠在同一张图上，用透明度区分当前层与其他层 -->
    <div
      class="floor-tab is-all"
      :class="{ 'is-active': showAll }"
      title="全部楼层：其他层的墙半透明叠加显示"
      @click="pickAll"
    >
      ALL
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 楼层切换器（画布右上角浮层）
 *
 * 为什么不用顶部那个下拉框：
 *   下拉框要两次点击才切一层，而且收起状态完全看不出「这户到底有几层」。
 *   楼层是空间概念，竖排标签符合直觉 —— 参考的行业做法也是竖排（3F/2F/1F/B1/ALL）。
 *
 * `floor_index` 的语义：1 是一层，2 是二层，负数表示地下（-1 = B1）。
 * 排序按它倒序，所以最上面是最顶层，和真实楼梯方向一致。
 */
import { computed } from 'vue'
import type { DesignerFloorplan } from '@/api/saas/plan/designer'

const props = defineProps<{
  floorplans: DesignerFloorplan[]
  activeId: any
  showAll: boolean
}>()
const emit = defineEmits<{
  (e: 'pick', id: any): void
  (e: 'pick-all'): void
}>()

const sorted = computed(() =>
  [...props.floorplans].sort((a, b) => (b.floorIndex ?? 1) - (a.floorIndex ?? 1))
)

/** 3F / 2F / 1F / B1：地下室用 B 前缀，避免出现「-1F」这种不专业的写法 */
const shortLabel = (f: DesignerFloorplan): string => {
  const idx = f.floorIndex ?? 1
  return idx < 0 ? `B${-idx}` : `${idx}F`
}

const pick = (id: any) => emit('pick', id)
const pickAll = () => emit('pick-all')
</script>

<style lang="scss" scoped>
.floor-switcher {
  position: absolute;
  top: 16px;
  right: 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 4px;
  background: rgb(255 255 255 / 94%);
  border: 1px solid var(--border-color, var(--color-palette-ebeef5));
  border-radius: 8px;
  box-shadow: 0 2px 10px rgb(28 27 46 / 8%);
  /* 浮层不挡画布：只有标签本身接收点击 */
  pointer-events: auto;
}

.floor-tab {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 26px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary, var(--color-palette-6b7280));
  cursor: pointer;
  border-radius: 8px;
  transition: all 0.12s ease;

  &:hover {
    color: var(--el-color-primary);
    background: var(--state-info-bg);
  }

  &.is-active {
    color: var(--accent-text);
    background: var(--state-info-bg);
    box-shadow: inset 0 0 0 1px var(--color-palette-c7d2fe);
  }

  &.is-all {
    margin-top: 4px;
    font-size: 11px;
    letter-spacing: 0.5px;
    border-top: 1px solid var(--border-color, var(--color-palette-ebeef5));
    border-radius: 0 0 6px 6px;
  }
}
</style>
