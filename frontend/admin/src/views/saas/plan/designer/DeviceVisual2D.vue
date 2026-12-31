<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    设备状态的 2D 渲染器
    只消费 DeviceVisual（中间模型），不理解 HA 的原始状态。
    将来的 3D 渲染器实现同样的 props 即可替换，画布不需要改调用方式。
  -->
  <div class="dv" :class="[`dv--${domain}`, { 'is-off': !visual?.on, 'is-bad': visual?.available === false }]">
    <!-- 灯：发光光晕。用 radial-gradient 而不是大范围 box-shadow ———
         box-shadow 的模糊在集显上掉帧明显，几十盏灯同时亮会卡 -->
    <span v-if="domain === 'light' && glowOn" class="dv-glow" :style="glowStyle" />

    <!-- 窗帘：遮挡片，宽度 = 关合度 -->
    <span v-if="domain === 'cover'" class="dv-curtain" :style="curtainStyle" />

    <!-- 空调 / 风扇：气流线，条数与周期由风速决定 -->
    <template v-if="air">
      <span
        v-for="i in air.lines"
        :key="i"
        class="dv-air"
        :style="airStyle(i)"
      />
    </template>

    <!-- 状态点：不可用画灰、开启画主题色、关闭画空心 -->
    <span class="dv-dot" :style="dotStyle" />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { DeviceVisual } from '@/api/saas/plan/designer'
import { climateAirflow, coverOpacity, lightGlowColor, lightIntensity } from './deviceVisual'

const props = defineProps<{
  visual?: DeviceVisual
  /** 点位直径（px），跟随画布缩放由调用方传入 */
  size?: number
}>()

const domain = computed(() => props.visual?.domain || 'unknown')

const glowOn = computed(() => lightIntensity(props.visual) > 0)

const glowStyle = computed(() => {
  const color = lightGlowColor(props.visual)
  const intensity = lightIntensity(props.visual)
  // 半径随亮度增大，透明度也跟着走；1.4 倍是上限，再大就会盖住相邻房间
  const scale = 0.9 + intensity * 0.9
  return {
    background: `radial-gradient(circle, ${color} 0%, ${color}00 70%)`,
    opacity: String(0.35 + intensity * 0.55),
    transform: `scale(${scale.toFixed(2)})`,
    '--glow-color': color
  } as Record<string, string>
})

const curtainStyle = computed(() => {
  const closed = coverOpacity(props.visual)
  return {
    width: `${Math.round(closed * 100)}%`
  }
})

const air = computed(() => climateAirflow(props.visual))

const airStyle = (index: number) => {
  const cfg = air.value
  if (!cfg) {
    return {}
  }
  // 线条错开：延迟不同、长度不同，看起来才像风而不是一排等距的线
  const delay = ((index - 1) * cfg.durationSec) / cfg.lines
  const length = 60 + ((index * 37) % 50)
  return {
    borderColor: cfg.color,
    width: `${length}%`,
    animationDuration: `${cfg.durationSec}s`,
    animationDelay: `${delay.toFixed(2)}s`,
    top: `${12 + ((index - 1) * 100) / (cfg.lines + 1)}%`
  } as Record<string, string>
}

const dotStyle = computed(() => {
  const visual = props.visual
  if (visual?.available === false) {
    return { borderColor: 'var(--el-text-color-disabled)', background: 'transparent' }
  }
  if (visual?.on) {
    const color = visual.domain === 'light' ? lightGlowColor(visual) : 'var(--el-color-primary)'
    return { borderColor: color, background: color }
  }
  return { borderColor: 'var(--el-text-color-placeholder)', background: 'transparent' }
})
</script>

<style scoped>
.dv {
  position: relative;
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.dv-glow {
  position: absolute;
  inset: -120%;
  border-radius: 50%;
  pointer-events: none;
  transition:
    opacity 320ms ease-out,
    transform 320ms ease-out;
  will-change: opacity, transform;
}

.dv-curtain {
  position: absolute;
  right: 0;
  top: 10%;
  height: 80%;
  border-radius: 4px;
  background: var(--el-text-color-secondary);
  opacity: 0.55;
  transition: width 600ms ease-out;
  pointer-events: none;
}

.dv-air {
  position: absolute;
  left: 110%;
  height: 0;
  border-top: 1.5px dashed currentColor;
  opacity: 0.7;
  animation-name: dv-air-flow;
  animation-timing-function: linear;
  animation-iteration-count: infinite;
  pointer-events: none;
}

@keyframes dv-air-flow {
  from {
    transform: translateX(-6px) scaleX(0.6);
    opacity: 0;
  }
  35% {
    opacity: 0.75;
  }
  to {
    transform: translateX(16px) scaleX(1);
    opacity: 0;
  }
}

.dv-dot {
  width: 62%;
  height: 62%;
  border-radius: 50%;
  border: 2px solid var(--el-text-color-placeholder);
  box-sizing: border-box;
  transition:
    background-color 240ms ease-out,
    border-color 240ms ease-out;
}

.dv.is-bad {
  /* 不可用：整体降透明度，让人一眼看出这台设备失联，而不是"关着" */
  opacity: 0.45;
}

/* 尊重系统的「减少动态效果」设置：动效是好东西，但不能让人头晕 */
@media (prefers-reduced-motion: reduce) {
  .dv-glow,
  .dv-curtain,
  .dv-air {
    transition: none;
    animation: none;
  }
}
</style>
