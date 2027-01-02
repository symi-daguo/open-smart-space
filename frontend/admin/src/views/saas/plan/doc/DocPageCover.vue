<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    封面

    左 60% 文案、右 40% 满高图或大色块，对标参考版的 CoverSlide。
    没配图时右列落「渐层 + 首字水印 + 4px 竖线 + 内框」：竖线与内框是 border，纸上会印，
    客户「另存为 PDF」即使不输出背景，右栏也不会塌成白纸。
  -->
  <div class="cvr">
    <div class="cvr__main">
      <div class="cvr__brand">
        <span class="cvr__mark">{{ brandMark }}</span>
        <span class="cvr__brand-name">{{ view.subtitle || brand }}</span>
      </div>

      <!-- 标题与要点是一组，整组在品牌与页底之间垂直居中（同参考版的 justifyContent:center） -->
      <div class="cvr__body">
        <div class="cvr__head">
          <h1 class="cvr__display">{{ view.heading || page.label }}</h1>
          <!-- 一条 48×4 的强调短线：封面唯一的「图形」，也是标题区的落脚点 -->
          <span class="cvr__rule" aria-hidden="true"></span>
          <p v-if="view.body" class="cvr__lead">{{ view.body }}</p>
        </div>

        <!-- 要点：白卡胶囊 + 强调色圆点，紧跟标题组，作为封面的论据 -->
        <ul v-if="view.bullets.length" class="cvr__pills">
          <li v-for="(b, i) in view.bullets" :key="i">
            <i class="cvr__dot"></i>{{ b }}
          </li>
        </ul>

        <p v-if="view.quote" class="cvr__gold">{{ view.quote }}</p>
      </div>
    </div>

    <figure v-if="page.imageUrl" class="cvr__media">
      <!-- 过一道归一化：库里存的是上传时的绝对地址，客户在外面打开会指向他自己的机器 -->
      <img :src="assetUrl(page.imageUrl)" alt="" />
    </figure>
    <!-- 没有配图时右列不能空着：一块主题色 + 品牌首字的淡印，撑住封面的重心 -->
    <div v-else class="cvr__block" aria-hidden="true">
      <span class="cvr__frame"></span>
      <span class="cvr__watermark">{{ brandMark }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { DocPageVO } from '@/api/saas/plan/doc'
import { assetUrl } from '@/utils/assetUrl'

defineOptions({ name: 'DocPageCover' })

const props = defineProps<{
  page: DocPageVO
  brand: string
  /** 已过 customerText 净化的文案，父组件算好传进来，封面不再洗第二遍 */
  view: {
    heading: string
    subtitle: string
    body: string
    quote: string
    bullets: string[]
  }
}>()

/** 品牌首字放进强调色方块，代替 Logo 位 —— 换主题时自动跟着变 */
const brandMark = computed(() => (props.brand || '方').slice(0, 1))
</script>

<style scoped>
.cvr {
  display: grid;
  grid-column: 1 / -1;
  grid-template-columns: minmax(0, 1fr) 40%;
  height: 100%;
  overflow: hidden;
  background: var(--dp-paper);
}

/* ============ 左栏：文案 ============ */
/*
 * 两行栅格：品牌贴顶、文案组（标题+要点+金句）在 1fr 行里整组居中。
 * 不用 flex + margin:auto —— `margin-block: auto` 实测会被压成只剩 margin-top，
 * 整组沉到页底、上半页空掉 40%。
 */
.cvr__main {
  display: grid;
  grid-template-rows: auto minmax(0, 1fr);
  gap: var(--dp-gap-lg);
  min-width: 0;
  padding: var(--dp-pad);
}

.cvr__body {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: var(--dp-gap-lg);
  min-height: 0;
}

.cvr__brand {
  display: flex;
  gap: var(--dp-gap-sm);
  align-items: center;
}

.cvr__mark {
  display: grid;
  flex: none;
  place-items: center;
  width: var(--dp-ord);
  height: var(--dp-ord);
  font-size: var(--dp-fs-body);
  font-weight: 700;
  color: var(--color-palette-ffffff);
  background: var(--dp-accent);
  border-radius: var(--dp-radius-sm);
}

.cvr__brand-name {
  overflow: hidden;
  font-size: var(--dp-fs-note);
  line-height: var(--dp-lh-note);
  letter-spacing: 0.12em;
  color: var(--dp-sub);
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 标题组：主标 + 短线 + 副标，左对齐到内边距（别用 align-self:center，会把整组缩成内容宽再居中） */
.cvr__head {
  display: flex;
  flex-direction: column;
  gap: var(--dp-gap);
}

/* 封面主标 = 阶梯第一档 40px，比内页标题大 12px，翻页时能感到「这是另一层」 */
.cvr__display {
  margin: 0;
  overflow-wrap: anywhere;
  font-size: var(--dp-fs-display);
  font-weight: 700;
  line-height: var(--dp-lh-display);
  letter-spacing: -0.02em;
  color: var(--dp-text);
}

.cvr__rule {
  width: 48px;
  height: var(--dp-bar);
  background: var(--dp-accent);
  border-radius: 2px;
}

.cvr__lead {
  max-width: 40ch;
  margin: 0;
  overflow-wrap: anywhere;
  font-size: var(--dp-fs-body);
  line-height: var(--dp-lh-body);
  color: var(--dp-sub);
}

.cvr__pills {
  display: flex;
  flex-direction: column;
  gap: var(--dp-gap-sm);
  max-width: 100%;
  padding: 0;
  margin: 0;
  list-style: none;

  li {
    display: flex;
    gap: var(--dp-gap-sm);
    align-items: center;
    padding: var(--dp-gap-sm) var(--dp-gap);
    font-size: var(--dp-fs-body);
    line-height: var(--dp-lh-sub);
    color: var(--dp-text);
    background: var(--dp-card);
    border: 1px solid var(--dp-line);
    border-radius: var(--dp-radius);
    box-shadow: var(--dp-shadow-soft);
  }
}

.cvr__dot {
  flex: none;
  width: 6px;
  height: 6px;
  background: var(--dp-accent);
  border-radius: 50%;
}

.cvr__gold {
  max-width: 100%;
  padding: var(--dp-gap) var(--dp-gap-lg);
  margin: 0;
  overflow-wrap: anywhere;
  font-size: var(--dp-fs-body);
  font-weight: 500;
  line-height: var(--dp-lh-sub);
  color: var(--dp-text);
  background: var(--dp-inset);
  border-left: var(--dp-bar) solid var(--dp-accent);
  border-radius: 0 var(--dp-radius-sm) var(--dp-radius-sm) 0;
}

/* ============ 右栏：图 ============ */
.cvr__media {
  min-width: 0;
  min-height: 0;
  margin: 0;
  overflow: hidden;

  img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

/* ============ 右栏：无图时的色块 ============ */
/* 渐层（屏幕）+ 竖线 + 内框 + 水印（后三者纸上会印）；46%→18% 控制油墨量 */
.cvr__block {
  position: relative;
  min-width: 0;
  overflow: hidden;
  background: linear-gradient(
    165deg,
    color-mix(in srgb, var(--dp-accent) 46%, var(--dp-paper)),
    color-mix(in srgb, var(--dp-accent) 18%, var(--dp-paper))
  );
  border-left: var(--dp-bar) solid var(--dp-accent);
}

/* 内框：距离上/右/下各 24px 的一道发丝线，把色块收成一个「版面」 */
.cvr__frame {
  position: absolute;
  inset: var(--dp-gap-lg) var(--dp-gap-lg) var(--dp-gap-lg) 0;
  border: 1px solid var(--dp-rule);
}

/* 品牌首字压到 10%：远看是纹理，近看才是字，不抢标题 */
.cvr__watermark {
  position: absolute;
  right: -0.06em;
  bottom: -0.18em;
  font-size: 240px;
  font-weight: 700;
  line-height: 1;
  color: var(--dp-accent);
  opacity: 0.12;
}

/* ============ 打印兜底 ============ */
@media print {
  .cvr__pills li {
    border-color: var(--dp-rule);
    box-shadow: none;
  }
  /* 渐层与淡底在纸上要留下，否则右栏只剩两根线；水印是文字，会照常输出 */
  .cvr__mark,
  .cvr__block,
  .cvr__gold {
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
}

/*
 * ============ 屏幕态：不许静默裁内容 ============
 *
 * 封面内容比 16:9 页框高时（390 宽实测：框 183px、内容 429px），
 * 原来的 height: 100% + overflow: hidden 直接把下半页吃掉，客户看不到要点与金句。
 *
 * 屏幕上改成「至少撑满 + 纵向可滚」：内容装得下时高度行为与 height: 100% 完全一致
 * （栅格项默认 stretch），装不下时出现滚动条而不是消失。
 *
 * 只包在 @media screen 里 —— 打印块一个字没动，纸上仍由 @page 分页。
 */
@media screen {
  .cvr {
    height: auto;
    min-height: 100%;

    /* x 隐掉、y 可滚：只吃纵向溢出，横向不出滚动条 */
    overflow: hidden auto;
  }

  /*
   * 水印原来靠 right: -0.06em 做右侧出血，屏幕上会被页框裁掉 10px（实测 right 368 > 容器 358）。
   * 屏幕上收回到容器内；打印仍保留出血，纸上那 10px 本来就是设计的一部分。
   */
  .cvr__watermark {
    right: 0;
  }
}

@media screen and (width <= 860px) {
  .cvr {
    grid-template-columns: minmax(0, 1fr);
    height: auto;
  }

  .cvr__main {
    grid-template-rows: auto;
    gap: var(--dp-gap);
    padding: var(--dp-gap-lg) var(--dp-gap);
  }

  .cvr__display {
    font-size: var(--dp-fs-title);
  }

  .cvr__media,
  .cvr__block {
    height: 176px;
  }

  .cvr__watermark {
    font-size: 160px;
  }
}
</style>
