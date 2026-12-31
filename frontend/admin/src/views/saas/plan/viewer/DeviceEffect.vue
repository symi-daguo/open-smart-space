<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    设备「状态效果」层：光晕 / 窗帘遮挡 / 气流线

    为什么单独成一个组件而不是并进 DeviceVisual2D：
      设计器画布需要「圆点 + 状态」这套；
      演示画布要的是「产品图标 + 状态」，图标是主体，效果只能在背后淡淡地铺开。
      两边的结构不同，硬塞进一个组件会变成一堆 v-if。

    两份共用同一组纯函数（deviceVisual.ts），所以灯的色温、窗帘的遮挡比例、
    气流线的速度，两个画布看起来是一致的。
  -->
  <div class="de">
    <!-- 灯：发光光晕。用 radial-gradient 而不是大范围的 box-shadow ——
         box-shadow 的模糊在集显上掉帧明显，几十盏灯同时亮会卡 -->
    <span v-if="domain === 'light' && intensity > 0" class="de-glow" :style="glowStyle" />

    <!-- 窗帘：遮挡片，宽度 = 关合度 -->
    <span v-if="domain === 'cover'" class="de-curtain" :style="curtainStyle" />

    <!-- 空调 / 风扇：气流线，条数与周期由风速决定 -->
    <template v-if="air">
      <span v-for="i in air.lines" :key="i" class="de-air" :style="airStyle(i)" />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { DeviceVisual } from '@/api/saas/plan/designer'
import { climateAirflow, coverOpacity, lightGlowColor, lightIntensity } from '../designer/deviceVisual'

const props = withDefaults(
  defineProps<{
    visual?: DeviceVisual
    /** 演示发光增强（0~1）：小幅抬高光晕 opacity 上限，不改变光斑半径 */
    boost?: number
  }>(),
  { boost: 0.9 }
)

const domain = computed(() => props.visual?.domain || '')
const intensity = computed(() => lightIntensity(props.visual))

const glowStyle = computed(() => {
  const color = lightGlowColor(props.visual)
  const value = intensity.value
  /*
   * 点位光晕**只做「这盏灯亮着」的标记**，不承担房间照明。
   *
   * 照明交给 ViewerStage 的 roomGlows（按房间算一片光、被墙裁掉）。
   * 点位光晕如果铺太大，墙边的灯会把光洒到隔壁房间 —— 那不是光晕的问题，
   * 是「一个点代表不了整个房间的光」。分层之后各司其职：
   *   点位光晕 = 灯本身在发光（小而亮）
   *   房间光斑 = 灯照亮了这个空间（大而柔，被墙裁）
   */
  const scale = 0.9 + value * 0.7
  // 发光增强系数（clamp 到 0~1；默认 0.9 与 BEST_PRESET.glow 一致）；只抬 opacity 上限，不改半径、不用 filter
  const boost = Math.min(1, Math.max(0, Number(props.boost) || 0))
  return {
    // 中心到 58% 才淡出（原来 70% 太散，亮度被摊薄）
    background: `radial-gradient(circle, ${color} 0%, ${color}cc 32%, ${color}00 58%)`,
    opacity: String(0.5 + value * (0.42 + 0.25 * boost)),
    transform: `scale(${scale.toFixed(2)})`
  } as Record<string, string>
})

const curtainStyle = computed(() => ({
  width: `${Math.round(coverOpacity(props.visual) * 100)}%`
}))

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
</script>

<style scoped>
.de {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.de-glow {
  position: absolute;
  /*
   * 只做「灯珠本身在发光」的一小圈高光。
   *
   * 真正的照明范围已经交给 ViewerStage 的 lightSpots（按光束角算的物理光斑）和
   * roomGlows（房间整体照度）。这里再铺大就会和它们叠成一片糊，
   * 而且点位是反向缩放的（屏幕上恒定大小），铺大了不符合「光斑随图缩放」的物理。
   */
  inset: -38%;
  border-radius: 50%;
  /*
   * 这里**不用** mix-blend-mode。
   * 试过 plus-lighter / screen：浅色地板上两者都几乎看不出来 ——
   * 「光照亮房间」这件事靠混合模式是模拟不出来的，必须让环境先暗下去（见 ViewerStage 的 ambient）。
   * 环境暗了之后，普通的半透明径向渐变就足够像光。
   */
  pointer-events: none;
  /* 过渡是这个组件存在的意义：客户点场景时灯要「渐亮」而不是「跳亮」 */
  transition:
    opacity 420ms ease-out,
    transform 420ms ease-out;
  will-change: opacity, transform;
}

.de-curtain {
  position: absolute;
  top: 8%;
  right: -6%;
  height: 84%;
  border-radius: 3px;
  background: var(--el-text-color-secondary);
  opacity: 0.5;
  transition: width 620ms ease-out;
  pointer-events: none;
}

/*
 * 气流线：两端渐隐的柔线，不用 dashed。
 *
 * 原来是 `border-top: 1.5px dashed`，在深色主题下是一排硬边小方块 ——
 * 客户看着像「点位外面挂了一个虚线方框」，非常像没渲染完的边框。
 * 真实的风是看不到线的，只是空气在流动；这里要的是「有一点点在动」的暗示，
 * 不是画三条虚线。
 *
 * 改法：用水平渐变让两端淡出（没有起止端点），线宽 1.5px 保持纤细，
 * 整体半透明，配合原有的位移动画，看上去是「气流掠过」而不是「刮了三道痕」。
 */
.de-air {
  position: absolute;
  left: 105%;
  height: 1.5px;
  border-radius: 999px;
  background: linear-gradient(
    90deg,
    transparent 0%,
    currentColor 28%,
    currentColor 62%,
    transparent 100%
  );
  opacity: 0.55;
  opacity: 0.65;
  animation-name: de-air-flow;
  animation-timing-function: linear;
  animation-iteration-count: infinite;
  pointer-events: none;
}

@keyframes de-air-flow {
  from {
    opacity: 0;
    transform: translateX(-6px) scaleX(0.6);
  }

  35% {
    opacity: 0.7;
  }

  to {
    opacity: 0;
    transform: translateX(16px) scaleX(1);
  }
}

/* 尊重系统的「减少动态效果」设置：动效是好东西，但不能让人头晕 */
@media (prefers-reduced-motion: reduce) {
  .de-glow,
  .de-curtain {
    transition: none;
  }

  .de-air {
    animation: none;
  }
}
</style>
