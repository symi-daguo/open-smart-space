<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    页脚：左边品牌名，右边页码（"03 / 09"）

    写法对标参考版的 Footer：
    一条发丝线收口，两侧各一段 11px 注释字 —— 有页脚的一页才像「一页纸」，
    而不是一段从上面流下来的内容。

    页码拿不到序号时（组件只拿到单页，父级的 index 没有传进来）
    就显示页名，不硬编一个可能对不上的数字 —— 页码错了比没有更糟。
  -->
  <footer class="dpf">
    <span class="dpf__brand">{{ brand }}</span>
    <span class="dpf__no">{{ no }}</span>
  </footer>
</template>

<script setup lang="ts">
defineOptions({ name: 'DocPageFooter' })

defineProps<{
  /** 品牌名（品牌配置下发，缺省时不写死） */
  brand: string
  /** 页码文本，如 "03 / 09"；无序号时由父级传页名 */
  no: string
}>()
</script>

<style scoped>
.dpf {
  display: flex;
  flex-shrink: 0;
  gap: var(--dp-gap);
  align-items: center;
  justify-content: space-between;
  padding-top: var(--dp-gap-sm);
  margin-top: auto;
  border-top: 1px solid var(--dp-rule);
}

.dpf__brand,
.dpf__no {
  overflow: hidden;
  font-size: var(--dp-fs-note);
  line-height: var(--dp-lh-note);
  color: var(--dp-sub);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dpf__no {
  flex: none;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.08em;
  color: var(--dp-text);
}
</style>
