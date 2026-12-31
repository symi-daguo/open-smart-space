<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    金句条

    整宽、左侧 4px 强调竖线、文字 16px（不是 12px）——
    参考版的 QuoteBar：
    左侧 borderLeft 0.55cqw 实色 + surface 底 + 引号独立放大，
    结论句在整页里要有「换了个语气」的重量，而不是一行灰色小字。
  -->
  <p class="dgb">{{ text }}</p>
</template>

<script setup lang="ts">
defineOptions({ name: 'DocGoldBar' })

defineProps<{ text: string }>()
</script>

<style scoped>
.dgb {
  flex-shrink: 0;
  margin: 0;
  padding: var(--dp-gap) var(--dp-gap-lg);
  overflow-wrap: anywhere;
  font-size: var(--dp-fs-sub);
  font-weight: 500;
  line-height: var(--dp-lh-sub);
  color: var(--dp-text);
  background: var(--dp-inset);
  border-left: var(--dp-bar) solid var(--dp-accent);
  border-radius: 0 var(--dp-radius-sm) var(--dp-radius-sm) 0;
}

/*
 * 打印兜底：背景默认不输出。
 * 竖线是 border，会照常印出来；底色用 exact 保住，否则金句条在纸上只剩一段无边界的小字。
 */
@media print {
  .dgb {
    background: var(--dp-inset);
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
}

@media screen and (width <= 860px) {
  .dgb {
    padding: var(--dp-gap-sm) var(--dp-gap);
    font-size: var(--dp-fs-body);
  }
}
</style>
