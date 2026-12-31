<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    页眉：编号 + 页名 + 副标，下面压一条强调色细线

    这一层是「这是一本册子」和「白纸上堆字」的分界：
    编号给出翻页的位置感，页名说明这一页讲什么，副标补一句判断，
    细线把页眉和正文分开 —— 三个信息加一条线，比任何装饰都管用。

    写法对标参考版的 Folio：
    两位编号用强调色 + 字距拉开，紧跟一条 2px 竖线，副标靠右省略。

    编号拿不到时不留空位，用一个强调色小竖条占位，页眉重心不会偏。
  -->
  <header class="dph">
    <span v-if="seq" class="dph__no">{{ seq }}</span>
    <span class="dph__tick" aria-hidden="true"></span>
    <span class="dph__name">{{ label }}</span>
    <span v-if="sub" class="dph__sub">{{ sub }}</span>
  </header>
</template>

<script setup lang="ts">
defineOptions({ name: 'DocPageHeader' })

defineProps<{
  /** 两位数页码（如 "02"）；组件拿不到序号时留空，改用竖条占位 */
  seq?: string
  /** 页名，如「空间规划」 */
  label: string
  /** 页眉右侧副标，过长自动省略 */
  sub?: string
}>()
</script>

<style scoped>
.dph {
  display: flex;
  flex-shrink: 0;
  gap: var(--dp-gap-sm);
  align-items: center;
  padding-bottom: var(--dp-gap-sm);
  border-bottom: 1px solid var(--dp-line);
}

.dph__no {
  font-size: var(--dp-fs-body);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.12em;
  color: var(--dp-accent);
}

.dph__tick {
  flex: none;
  width: 2px;
  height: var(--dp-gap);
  background: var(--dp-accent);
  border-radius: 1px;
}

.dph__name {
  font-size: var(--dp-fs-body);
  font-weight: 600;
  line-height: var(--dp-lh-note);
  color: var(--dp-text);
  white-space: nowrap;
}

/*
 * 副标推到最右：页眉变成「左编号 / 中页名 / 右一句判断」三段式，
 * 一行里有两个对齐点，比挤在左边更容易扫读。
 */
.dph__sub {
  margin-left: auto;
  min-width: 0;
  overflow: hidden;
  font-size: var(--dp-fs-note);
  line-height: var(--dp-lh-note);
  color: var(--dp-sub);
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media screen and (width <= 860px) {
  .dph__sub {
    display: none;
  }
}
</style>
