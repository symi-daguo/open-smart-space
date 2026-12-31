<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    演示效果调节面板（轻量浮层）

    不用 el-dialog：它是模态遮罩，会把整张户型图盖住一层黑框 —— 用户明确抱怨过。
    这里只是一个 absolute 卡片，点按钮展开/收起，随时能关，不挡画布操作。
  -->
  <div class="dvp">
    <el-button size="small" @click="open = !open">
      <Icon icon="mdi:tune-variant" class="mr-4px" />
      演示效果
    </el-button>

    <transition name="dvp-pop">
      <div v-if="open" class="dvp__card" :class="`dvp__card--${placement}`">
        <div class="dvp__head">
          <span class="dvp__title">演示效果</span>
          <button class="dvp__close" aria-label="关闭" @click="open = false">
            <Icon icon="ep:close" :size="14" />
          </button>
        </div>

        <div class="dvp__row">
          <label>底图暗度</label>
          <span class="dvp__val">{{ dimPct }}%</span>
        </div>
        <el-slider v-model="dimModel" :min="0" :max="0.92" :step="0.01" :show-tooltip="false" />

        <div class="dvp__row">
          <label>图标亮度</label>
          <span class="dvp__val">{{ glowPct }}%</span>
        </div>
        <el-slider v-model="glowModel" :min="0" :max="1" :step="0.01" :show-tooltip="false" />

        <el-button size="small" class="dvp__reset" @click="reset">恢复最佳演示效果</el-button>
        <p class="dvp__tip">只压暗户型底图，点位与灯光保持原亮度</p>
      </div>
    </transition>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { BEST_PRESET } from './useDemoVisual'

const props = withDefaults(
  defineProps<{
    dim: number
    glow: number
    /** 卡片展开方向：顶部操作台用 bottom（向下），画布右下角用 top（向上，避免出界） */
    placement?: 'bottom' | 'top'
  }>(),
  { placement: 'bottom' }
)

const emit = defineEmits<{
  'update:dim': [value: number]
  'update:glow': [value: number]
}>()

const open = ref(false)

const dimPct = computed(() => Math.round(props.dim * 100))
const glowPct = computed(() => Math.round(props.glow * 100))

/** 受控 v-model：值来自 props，改动通过 emit 交回父级的 ref */
const dimModel = computed({
  get: () => props.dim,
  set: (v: number) => emit('update:dim', Number(v))
})
const glowModel = computed({
  get: () => props.glow,
  set: (v: number) => emit('update:glow', Number(v))
})

/**
 * 恢复最佳：把 BEST_PRESET 通过 v-model 写回父级。
 * 不调 useDemoVisual().resetBest() —— 那会新建一个互不相干的实例，改不到父级的 ref。
 */
const reset = () => {
  emit('update:dim', BEST_PRESET.dim)
  emit('update:glow', BEST_PRESET.glow)
}
</script>

<style lang="scss" scoped>
.dvp {
  position: relative;
  display: inline-flex;
}

.dvp__card {
  position: absolute;
  right: 0;
  z-index: 30;
  width: 236px;
  padding: 12px 14px 10px;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 12px;
  box-shadow: 0 10px 30px rgb(28 27 46 / 16%);
}

.dvp__card--bottom {
  top: calc(100% + 8px);
}

.dvp__card--top {
  bottom: calc(100% + 8px);
}

.dvp__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.dvp__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.dvp__close {
  display: inline-flex;
  padding: 2px;
  color: var(--text-secondary);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 4px;

  &:hover {
    background: var(--surface-hover);
  }
}

.dvp__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-regular);
}

.dvp__val {
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary);
}

.dvp__reset {
  width: 100%;
  margin-top: 12px;
}

.dvp__tip {
  margin: 8px 0 0;
  font-size: 11px;
  line-height: 1.5;
  color: var(--text-placeholder);
}

.dvp-pop-enter-active,
.dvp-pop-leave-active {
  transition:
    opacity 140ms ease,
    transform 140ms ease;
}

.dvp-pop-enter-from,
.dvp-pop-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}
</style>
