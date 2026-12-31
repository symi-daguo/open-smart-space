<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    要点卡组

    一条要点拆成「标题 + 说明」两行：库里两种写法都能拆 ——
    「清单范围：…」按冒号拆，「灯光 8 个点位全部接入，按空间分组…」按第一个逗号拆。
    拆不出来就整条当标题，不截断、不改写，客户看到的内容和原文一字不差。

    视觉锚点是左边的序号块：32×32 强调色淡底方块 + 01/02/03。
    参考版的 PointCard：
    每张卡左侧一枚编号徽章，标题与说明拉开字重与颜色 —— 卡片没有序号时
    整组卡就是四块一样的白砖，扫不出顺序，也看不出「这是三条并列的结论」。
  -->
  <ul class="dbc" :class="[`cols-${cols}`, { 'is-fill': rows >= 2 }]">
    <li v-for="(c, i) in cards" :key="i" class="dbc__card" :class="{ 'is-solo': !c.sub }">
      <span class="dbc__ord">{{ String(i + 1).padStart(2, '0') }}</span>
      <div class="dbc__text">
        <p class="dbc__title">{{ c.title }}</p>
        <p v-if="c.sub" class="dbc__sub">{{ c.sub }}</p>
      </div>
    </li>
  </ul>
</template>

<script setup lang="ts">
import { computed } from 'vue'

defineOptions({ name: 'DocBulletCards' })

const props = defineProps<{ items: string[] }>()

/**
 * 条数 → 列数
 *
 * ≤3 条单列（一条一行，序号块撑住左端）；4 条两列；5–6 条三列。
 * 四列会把二十来个字压成六行，卡片又窄又高，读起来像竖排。
 */
const cols = computed(() => {
  const n = props.items.length
  if (n <= 3) {
    return 1
  }
  if (n === 4) {
    return 2
  }
  return n <= 6 ? 3 : 4
})

/**
 * 行数：≥2 行时整组吃掉剩余高度（见 .dbc.is-fill）。
 * 只有一行时不拉伸 —— 一张 300px 高的单行卡看着像没做完。
 */
const rows = computed(() => Math.ceil(props.items.length / cols.value))

/** 标题与说明的分隔：中文冒号 / 英文冒号 / 竖线 / 间隔号 */
const SPLIT = /^(.{2,15}?)[：:｜|·]\s*(.+)$/

const cards = computed(() =>
  props.items.map((text) => {
    const m = text.match(SPLIT)
    if (m) {
      return { title: m[1].trim(), sub: m[2].trim() }
    }
    // 没有分隔符时退一步：拿第一个逗号切开，标题控制在 16 字内才切
    const comma = text.indexOf('，')
    if (comma > 2 && comma <= 16 && comma < text.length - 2) {
      return { title: text.slice(0, comma).trim(), sub: text.slice(comma + 1).trim() }
    }
    return { title: text, sub: '' }
  })
)
</script>

<style scoped>
/*
 * 卡片高度：整组吃掉剩余高度，卡片本身按内容高，多出来的空间用 space-evenly 均布。
 *
 * 两次返工的经验：
 *   1) `flex:none + align-content:start` → 只有 1 行要点时（报价页 4 条、交付页 4 条）
 *      内容只到 164px，页面 648px，**下方 484px = 75% 纯白**，客户以为没加载完。
 *   2) `flex:1 + grid-auto-rows:1fr` → 7 条排 3 行时每张卡拉到 100px，
 *      卡内只有两行字、下面一大片空 —— 从「页面空」变成「卡片空」，同样难看。
 *
 * 正解（照参考版的做法）：整组 flex:1 吃满高度，但行高按 min-content，
 * 多余空间交给 align-content 均布 —— 单行时上下居中，多行时行间拉开，
 * 卡片永远不会被拉成空壳，页面也永远不会留一大块白。
 */
.dbc {
  display: grid;
  flex: 1 1 auto;
  /*
   * stretch + 1fr：卡片本身吃掉多余高度（参考版的做法），而不是把间隙拉大。
   * space-evenly 试过——两行卡之间拉开 100px，看着像四张孤立浮岛，
   * 客户会问「中间是不是少东西」。卡片变高、间距恒定更像整套版式。
   * 卡片内容垂直居中（.dbc__card 已是 align-items:center），所以变高不等于变空。
   */
  align-content: stretch;
  grid-auto-rows: minmax(min-content, 1fr);
  gap: var(--dp-gap);
  min-height: 0;
  padding: 0;
  margin: 0;
  list-style: none;

  &.cols-2 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  &.cols-3 {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  &.cols-1 {
    grid-template-columns: minmax(0, 1fr);
  }

  &.cols-4 {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

/*
 * 多行要点铺满内容区：行高跟着容器长，页面底部不再空出一大块。
 * 卡片内容仍然垂直居中（见 .dbc__card），多出来的高度上下均分，读起来是「留白」不是「没加载完」。
 */
.dbc.is-fill {
  /* 默认已经是 fill（见 .dbc），这里只把卡片内容在多余高度里垂直居中 */
  grid-auto-rows: minmax(min-content, auto);

  .dbc__card {
    align-items: center;
  }
}

/* 卡片：白卡 + 1px 淡线 + 极淡阴影，层次来自亮度差，不靠粗描边 */
.dbc__card {
  display: flex;
  gap: var(--dp-gap);
  align-items: center;
  min-width: 0;
  min-height: 80px;
  padding: var(--dp-gap);
  overflow: hidden;
  background: var(--dp-card);
  border: 1px solid var(--dp-line);
  border-radius: var(--dp-radius);
  box-shadow: var(--dp-shadow-soft);
}

/* 序号块：32×32 强调色淡底，卡片里唯一的色块，一眼先看到顺序 */
.dbc__ord {
  display: grid;
  flex: none;
  place-items: center;
  width: var(--dp-ord);
  height: var(--dp-ord);
  font-size: var(--dp-fs-body);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  line-height: 1;
  color: var(--dp-accent);
  background: var(--dp-accent-soft);
  border-radius: var(--dp-radius-sm);
}

.dbc__text {
  display: flex;
  flex-direction: column;
  gap: var(--dp-gap-sm);
  min-width: 0;
}

.dbc__title {
  margin: 0;
  overflow-wrap: anywhere;
  font-size: var(--dp-fs-sub);
  font-weight: 600;
  line-height: var(--dp-lh-sub);
  color: var(--dp-text);
}

.dbc__sub {
  margin: 0;
  overflow-wrap: anywhere;
  font-size: var(--dp-fs-body);
  line-height: var(--dp-lh-body);
  color: var(--dp-sub);
}

/*
 * 单列：编号 + 标题 + 说明在同一行排开（规格表式读法）。
 * 原来标题与说明上下叠在卡片左侧，1088px 宽的卡右边全空 —— 三条要点撑不满一页，
 * 看着像「内容没写完」。拆成左右两栏后，一行字把整张卡吃掉，留白变成节奏。
 */
.dbc.cols-1 .dbc__card {
  display: grid;
  grid-template-columns: var(--dp-ord) minmax(0, 34%) minmax(0, 1fr);
  align-items: center;
  column-gap: var(--dp-gap);
}

/* 标题与说明之间一道发丝线：告诉读者这是两栏，而不是「标题后面跟了一大段空白」 */
.dbc.cols-1 .dbc__sub {
  padding-left: var(--dp-gap-lg);
  border-left: 1px solid var(--dp-line);
}

/* 说明要参与栅格：包一层的 flex 会把两行字重新叠起来 */
.dbc.cols-1 .dbc__text {
  display: contents;
}

/* 没有说明的条目：标题独占后两栏，不做「左边一堆字、右边一片空」 */
.dbc.cols-1 .dbc__card.is-solo .dbc__title {
  grid-column: 2 / -1;
}

/*
 * 打印兜底：浏览器默认不打印背景色。
 * 卡片靠发丝线保边界；序号块的淡底必须开 exact，否则 PDF 里只剩一个孤零零的数字。
 */
@media print {
  .dbc__card {
    border-color: var(--dp-rule);
    box-shadow: none;
  }

  .dbc__ord {
    background: var(--dp-accent-soft);
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
}

@media screen and (width <= 860px) {
  .dbc {
    grid-auto-rows: auto;

    &.cols-2,
    &.cols-3,
    &.cols-4 {
      grid-template-columns: minmax(0, 1fr);
    }
  }

  .dbc__card {
    gap: var(--dp-gap-sm);
    min-height: 0;
    padding: var(--dp-gap-sm) var(--dp-gap);
  }

  /* 手机上宽度不够，单列的「标题 / 说明」两栏回到上下叠 */
  .dbc.cols-1 .dbc__card {
    display: flex;
  }

  .dbc.cols-1 .dbc__text {
    display: flex;
    flex-direction: column;
    gap: var(--dp-gap-sm);
  }

  .dbc__title {
    font-size: var(--dp-fs-body);
  }
}
</style>
