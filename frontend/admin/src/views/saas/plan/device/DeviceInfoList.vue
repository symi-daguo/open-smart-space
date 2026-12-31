<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!-- 只读设备信息：分享页关掉设备控制、或点位本身没有可控能力时用它 -->
  <div class="dil">
    <dl class="dil__list">
      <div><dt>状态</dt><dd>{{ visual?.stateText || '—' }}</dd></div>
      <div><dt>房间</dt><dd>{{ roomName || '未关联' }}</dd></div>
      <div v-if="model"><dt>型号</dt><dd>{{ model }}</dd></div>
    </dl>
    <p v-if="note" class="dil__note">{{ note }}</p>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'DeviceInfoList' })

defineProps<{
  /** 设备视觉状态（只取 stateText） */
  visual?: any
  roomName?: string
  model?: string
  /** 附注：说明为什么这里没有控件 */
  note?: string
}>()
</script>

<style scoped>
.dil__list {
  margin: 0 0 8px;

  div {
    display: flex;
    gap: 10px;
    padding: 5px 0;
    font-size: 12.5px;
  }

  dt {
    flex-shrink: 0;
    width: 40px;
    color: var(--text-secondary);
  }

  dd {
    margin: 0;
    color: var(--text-primary);
    overflow-wrap: anywhere;
  }
}

.dil__note {
  margin: 10px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}
</style>
