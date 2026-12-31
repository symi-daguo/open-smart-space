<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    点位清单

    <p>为什么要有它：左栏原本只有「灯光 2/8」这类三行计数，
    下面六百多像素全是空的 —— 演示时客户问「这间房装了什么」，
    设计师还得在图上一个个点。

    <p>清单铺满左栏的剩余高度，点位多时自己滚动，不会把底部的
    「分享给客户」按钮顶下去。
  -->
  <div class="vsl">
    <div class="vsl__head">
      <span>点位清单</span>
      <em>{{ items.length }}</em>
    </div>
    <div v-if="items.length" class="vsl__list">
      <button
        v-for="item in items"
        :key="item.id"
        class="vsl__row"
        :class="{ 'is-on': String(activeId) === String(item.id) }"
        @click="emit('pick', item)"
      >
        <Icon :icon="iconOf(item)" :size="14" class="vsl__icon" />
        <span class="vsl__name">{{ itemDisplayName(item) || '设备' }}</span>
        <span class="vsl__room">{{ roomNameOf(item) || '未关联' }}</span>
      </button>
    </div>
    <p v-else class="vsl__empty">这一层还没有放点位</p>
  </div>
</template>

<script setup lang="ts">
import { itemDisplayName } from './deviceLabels'

defineOptions({ name: 'ViewerSideList' })

const props = defineProps<{
  items: any[]
  rooms: any[]
  activeId?: any
}>()

const emit = defineEmits<{ pick: [item: any] }>()

/**
 * 设备域 → 图标
 *
 * 全项目统一 mdi（Spec 锁定的那一套），不用 emoji ——
 * emoji 在安卓与 iOS 上字形差异很大，客户截图发过来经常是个方框。
 */
const ICON_BY_DOMAIN: Record<string, string> = {
  light: 'mdi:lightbulb-on-outline',
  cover: 'mdi:curtains',
  climate: 'mdi:air-conditioner',
  switch: 'mdi:light-switch',
  fan: 'mdi:fan',
  sensor: 'mdi:thermometer',
  binary_sensor: 'mdi:motion-sensor',
  media_player: 'mdi:speaker',
  lock: 'mdi:lock-outline',
  camera: 'mdi:cctv'
}

const iconOf = (item: any) => {
  const domain = item?.deviceVisual?.domain
  return ICON_BY_DOMAIN[domain] || 'mdi:map-marker-radius-outline'
}

const roomNameOf = (item: any) => {
  const room = props.rooms.find((r) => String(r.id) === String(item?.roomId))
  return room?.name || ''
}
</script>

<style lang="scss" scoped>
.vsl {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  margin-top: 4px;
  overflow: hidden;
}

.vsl__head {
  display: flex;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary);
  border-bottom: 1px solid var(--border-light);

  em {
    font-size: 11px;
    font-style: normal;
    font-weight: 400;
    color: var(--text-secondary);
  }
}

.vsl__list {
  flex: 1;
  min-height: 0;
  padding: 4px;
  margin-top: 6px;
  overflow-y: auto;
  /*
   * 给清单区一层浅底：点位少（一居室可能只有 8 条）时下面必然还空着，
   * 透明背景会让那段空看起来像「页面没加载完」；有底色就是一个面板的下沿。
   */
  background: var(--surface-subtle);
  border-radius: 6px;
}

.vsl__row {
  display: flex;
  gap: 7px;
  align-items: center;
  width: 100%;
  padding: 5px 6px;
  font-size: 12px;
  color: var(--text-regular);
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 5px;

  &:hover {
    background: var(--surface-hover);
  }

  &.is-on {
    color: var(--accent-text);
    background: var(--state-info-bg);
  }
}

.vsl__icon {
  flex: none;
  color: var(--text-secondary);
}

/* 名字吃掉剩余宽度并省略：房间名固定右侧，扫描时不用来回找 */
.vsl__name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vsl__room {
  flex: none;
  max-width: 76px;
  overflow: hidden;
  font-size: 11px;
  color: var(--text-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vsl__empty {
  margin: 12px 0 0;
  font-size: 11.5px;
  color: var(--text-placeholder);
}
</style>
