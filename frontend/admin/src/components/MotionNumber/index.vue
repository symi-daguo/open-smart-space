<script setup lang="ts">
import { toRef } from 'vue'
import { useCountUp } from '@/hooks/web/useMotionFx'

/**
 * 数字滚动。
 *
 * 为什么单独抽组件：`v-for` 里不能直接调 composable（每项都会建一套 watch/animation），
 * 抽成组件后每张卡片自己持有动画，卸载时自动停。
 *
 * 为什么用 tabular-nums：滚动过程中千分位会从「1,2」变到「1,234」，
 * 数字字宽不等会让整行左右抖，比不滚动还难看。
 */
const props = withDefaults(
  defineProps<{
    value: number | null | undefined
    decimals?: number
    prefix?: string
    suffix?: string
    thousands?: boolean
    duration?: number
  }>(),
  { decimals: 0, prefix: '', suffix: '', thousands: true, duration: 0.9 }
)

const { display } = useCountUp(toRef(props, 'value'), {
  decimals: props.decimals,
  prefix: props.prefix,
  suffix: props.suffix,
  thousands: props.thousands,
  duration: props.duration
})
</script>

<template>
  <span class="motion-number">{{ display }}</span>
</template>

<style scoped>
.motion-number {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum';
}
</style>
