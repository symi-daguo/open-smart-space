<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    概览指标带

    为什么要有它：分享页以前左上角只有 3 行「灯光 2/8」的小字，
    下面 500px 全空 —— 客户打开链接第一眼既不知道这套方案多大，
    也不知道自己该看什么。把方案规模摊成一条横带，首屏就没有空地了。

    全宽铺满而不是居中窄条：宽度不够时靠 grid 自动换行，不留右半边空白。
  -->
  <div class="ssb">
    <div v-for="item in stats" :key="item.label" class="ssb__cell">
      <Icon :icon="item.icon" :size="17" class="ssb__icon" />
      <div class="ssb__text">
        <strong>
          {{ item.value }}<em v-if="item.unit">{{ item.unit }}</em>
        </strong>
        <span>{{ item.label }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

defineOptions({ name: 'ShareStatsBar' })

const props = defineProps<{
  floorCount: number
  roomCount: number
  itemCount: number
  deviceCount: number
  sceneCount: number
  /** 房间面积合计，0 表示没填面积 */
  areaSqm: number
}>()

/** 没值的指标直接不显示 —— 摆一个「0 ㎡」比不摆更像数据没填对 */
const stats = computed(() => {
  const list = [
    { label: '楼层', value: props.floorCount, unit: '', icon: 'mdi:layers-outline' },
    { label: '空间', value: props.roomCount, unit: '', icon: 'mdi:floor-plan' },
    { label: '点位', value: props.itemCount, unit: '', icon: 'mdi:map-marker-radius-outline' },
    { label: '设备', value: props.deviceCount, unit: '', icon: 'mdi:devices' },
    { label: '场景', value: props.sceneCount, unit: '', icon: 'mdi:play-box-multiple-outline' },
    {
      label: '覆盖面积',
      value: Math.round(props.areaSqm),
      unit: '㎡',
      icon: 'mdi:ruler-square'
    }
  ]
  return list.filter((s) => Number(s.value) > 0)
})
</script>

<style scoped>
.ssb {
  display: grid;
  flex-shrink: 0;
  grid-auto-columns: minmax(0, 1fr);
  grid-auto-flow: column;
  gap: 1px;
  background: var(--border-base);
  border-bottom: 1px solid var(--border-base);
}

.ssb__cell {
  display: flex;
  gap: 9px;
  align-items: center;
  justify-content: center;
  padding: 11px 10px;
  background: var(--surface-card);
}

.ssb__icon {
  flex: none;
  color: var(--accent-text);
}

.ssb__text {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;

  strong {
    font-size: 17px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    line-height: 1.2;
    color: var(--text-primary);
  }

  em {
    margin-left: 1px;
    font-size: 11px;
    font-style: normal;
    font-weight: 500;
    color: var(--text-secondary);
  }

  span {
    overflow: hidden;
    font-size: 11px;
    line-height: 1.3;
    color: var(--text-secondary);
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

/* 窄屏把指标折成多行。用 auto-fit 而不是写死 3 列：没填面积时只有 4 项，
   写死 3 列会第二行只放 1 个、右边空两格 */
@media (max-width: 860px) {
  .ssb {
    grid-auto-flow: row;
    grid-template-columns: repeat(auto-fit, minmax(104px, 1fr));
  }

  .ssb__cell {
    justify-content: flex-start;
    padding: 9px 10px;
  }

  .ssb__text strong {
    font-size: 15px;
  }
}

@media print {
  .ssb {
    display: none !important;
  }
}
</style>
