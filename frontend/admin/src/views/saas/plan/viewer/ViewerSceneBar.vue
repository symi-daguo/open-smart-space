<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    演示页的场景条

    为什么放在舞台上方而不是侧边：
      客户看方案时视线在户型图上，场景是「让图动起来」的遥控器 ——
      放上方手指够得着、视线不用离开。侧边留给设备清单和报价。
  -->
  <div class="vsb" v-if="scenes.length">
    <div class="vsb__list">
      <button
        v-for="scene in scenes"
        :key="scene.code"
        class="vsb__chip"
        :class="{ 'is-active': activeCode === scene.code, 'is-partial': isPartial(scene) }"
        :title="tipOf(scene)"
        @click="emit('play', scene)"
      >
        <Icon :icon="scene.iconKey || 'mdi:palette-outline'" :size="16" class="vsb__ico" />
        <span class="vsb__name">{{ shortName(scene) }}</span>
        <!-- 播放中：底部一条细进度，客户知道「还在走」 -->
        <i v-if="activeCode === scene.code && stepTotal" class="vsb__bar">
          <b :style="{ width: `${Math.round((step / stepTotal) * 100)}%` }" />
        </i>
      </button>
    </div>

    <div class="vsb__right" v-if="!hideAdmin || activeCode">
      <!--
        免登录演示页（?token=）不渲染这三个入口：
        「投屏到电视」要登录态才能调 HA，「展厅设置」是门店配置项，
        「真实下发」在免登录页已被 onAction 直接拦掉，留着只是个点了没反应的开关。
        场景胶囊本身必须留 —— 那正是客户要看的演示。
      -->
      <template v-if="!hideAdmin">
        <el-tooltip
          content="先在本地演示动画，不下发真机。门店在客户家现场时可以打开，灯会真的动。"
          placement="bottom"
        >
          <el-switch
            v-model="realDispatch"
            size="small"
            active-text="真实下发"
            :disabled="playing"
            @change="(v: any) => emit('toggle-dispatch', !!v)"
          />
        </el-tooltip>
        <el-button size="small" type="primary" plain :disabled="playing" @click="emit('cast')">
          <Icon icon="mdi:cast" :size="14" style="margin-right: 4px" />投屏到电视
        </el-button>
        <el-button link size="small" title="展厅设备设置" @click="emit('config')">
          <Icon icon="mdi:cog-outline" :size="14" />
        </el-button>
      </template>
      <el-button v-if="activeCode" link size="small" @click="emit('reset')">复位</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 场景条：八大主流场景一键体验
 *
 * 只负责展示与事件，播放逻辑在 useScenePlay（谁拿到 items 谁负责改状态）。
 */
import { ref } from 'vue'
import type { PlanScene } from '@/api/saas/plan/designer'

defineProps<{
  scenes: PlanScene[]
  activeCode: string | null
  playing: boolean
  step: number
  stepTotal: number
  /** 免登录演示页：隐藏登录态才能用的管理入口（投屏 / 展厅设置 / 真实下发） */
  hideAdmin?: boolean
}>()

const emit = defineEmits<{
  (e: 'play', scene: PlanScene): void
  (e: 'reset'): void
  (e: 'toggle-dispatch', value: boolean): void
  (e: 'cast'): void
  (e: 'config'): void
}>()

/** 真实下发开关：默认关（演示不该在客户家乱开灯） */
const realDispatch = ref(false)

/** 「回家模式」→「回家」：胶囊要窄，8 个才能一排放得下 */
const shortName = (scene: PlanScene) => (scene.name || '').replace(/模式$/, '')

/** 动作没全匹配上时给个提示，避免客户以为方案缺斤少两 */
const isPartial = (scene: PlanScene) =>
  scene.totalActions > 0 && scene.matchedActions < scene.totalActions

const tipOf = (scene: PlanScene) => {
  const base = scene.description || scene.name
  if (!isPartial(scene)) {
    return base
  }
  return `${base}\n（本方案有 ${scene.matchedActions}/${scene.totalActions} 条动作能落到点位上，缺的房间会自动跳过）`
}
</script>

<style lang="scss" scoped>
.vsb {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
}

/*
 * 960 视口下列表只有 651px 可滚宽度、内容 856px —— 安防布防/全屋关闭被裁掉，
 * 而且 scrollbar 是隐藏的，客户不知道右边还有两个场景。
 * 用 mask 做右侧渐隐：不影响点击，但能看出「还有内容」。
 */
.vsb__list {
  mask-image: linear-gradient(90deg, var(--color-palette-000000) 92%, transparent 100%);
  -webkit-mask-image: linear-gradient(90deg, var(--color-palette-000000) 92%, transparent 100%);
  display: flex;
  gap: 6px;
  flex: 1;
  overflow-x: auto;
  scrollbar-width: none;

  &::-webkit-scrollbar {
    display: none;
  }
}

.vsb__chip {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 13px;
  font-size: 13px;
  white-space: nowrap;
  cursor: pointer;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color);
  border-radius: 999px;
  transition: all 0.18s ease;

  &:hover {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  /* 播放中：实心高亮，客户一眼知道现在是哪一档 */
  &.is-active {
    color: var(--color-palette-ffffff);
    background: var(--el-color-primary);
    border-color: var(--el-color-primary);
    box-shadow: 0 2px 8px rgb(0 0 0 / 12%);
  }

  /* 动作没全匹配：虚线边框提示「这档在本方案只落了一部分」 */
  &.is-partial:not(.is-active) {
    border-style: dashed;
  }
}

.vsb__ico {
  flex-shrink: 0;
}

.vsb__bar {
  position: absolute;
  right: 10px;
  bottom: 3px;
  left: 10px;
  height: 2px;
  overflow: hidden;
  background: rgb(255 255 255 / 28%);
  border-radius: 2px;

  b {
    display: block;
    height: 100%;
    background: rgb(255 255 255 / 92%);
    border-radius: 2px;
    transition: width 0.25s linear;
  }
}

.vsb__right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  padding-left: 6px;
  border-left: 1px solid var(--el-border-color-lighter);
}
</style>
