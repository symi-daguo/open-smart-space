<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    方案交付册（深灰舞台 + 16:9 逐页）

    <p>客户拿到的是一条 HTML 链接。以前这条链接里只有一张能点的户型图，
    「看设计」三个字撑不起来；现在把册子整本下发，需求、空间、场景、设备、
    交付说明都在里面 —— 而且和打印出来的 PDF 是同一份数据、同一个渲染组件。

    <p><b>为什么是深灰舞台 + 16:9</b>：这是展厅挂画的做法。页面本身有主题色，
    放在浅灰页面上会和页面背景糊在一起（浅色主题的册子几乎是白纸上放白纸）；
    换成深灰墙面之后，页面靠阴影浮起来，页与页的分界一目了然。
    16:9 是幻灯片的标准比例，一页一屏，客户滚一次看一页。

    <p>单页渲染直接复用 {@code DocPagePreview}，不在这里写第二套版式。
    参考项目也是这么做的：分享页与交付 PPT 共用同一份页序与同一个
    页面组件。各写一套的后果是「客户在手机上看到的，和收到的文件不一样」。
  -->
  <section v-if="pages.length" class="sdk">
    <div class="sdk__inner">
      <header class="sdk__head">
        <div>
          <p class="sdk__kicker">方案交付册</p>
          <h2 class="sdk__title">共 {{ pages.length }} 页 · 逐页往下看</h2>
        </div>
        <div class="sdk__actions">
          <button class="sdk__present" @click="emit('present')">
            <Icon icon="mdi:presentation-play" :size="16" />
            <span>全屏演示</span>
          </button>
          <button class="sdk__print" @click="emit('print')">
            <Icon icon="mdi:file-pdf-box" :size="16" />
            <span>存为 PDF</span>
          </button>
        </div>
      </header>

      <div class="sdk__list">
        <!-- 封面只在纸上出现（见 sdk__sheet--print-cover）：PDF 要有封面，网页不需要 -->
        <article v-if="coverPage" class="sdk__sheet sdk__sheet--print-cover">
          <div class="sdk__frame">
            <DocPagePreview :page="coverPage" :theme="theme" />
          </div>
        </article>
        <article v-for="(page, index) in pages" :key="page.type" class="sdk__sheet">
          <div class="sdk__frame">
            <DocPagePreview :page="page" :theme="theme" :index="index" :total="pages.length" :canvas="!isNarrow" />
          </div>
          <span class="sdk__no">{{ String(index + 1).padStart(2, '0') }}</span>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { DocThemeVO, PlanDocVO } from '@/api/saas/plan/doc'
import DocPagePreview from '../doc/DocPagePreview.vue'

defineOptions({ name: 'ShareDeck' })

/**
 * 窄屏（≤860px）不锁 16:9：沿用 CSS 里的流式版式（见下方 @media），
 * 桌面宽屏交给 DocPagePreview 的 1280×720 设计画布缩放（v1.0.9），
 * 否则 1152 宽的纸里按原字号排版会把「方案概览」最后一行卡片顶到页脚上。
 */
const isNarrow = ref(false)
let narrowMq: MediaQueryList | null = null
const onNarrowChange = (e: MediaQueryListEvent) => {
  isNarrow.value = e.matches
}
onMounted(() => {
  if (typeof window === 'undefined' || !window.matchMedia) return
  narrowMq = window.matchMedia('(max-width: 860px)')
  isNarrow.value = narrowMq.matches
  narrowMq.addEventListener('change', onNarrowChange)
})
onBeforeUnmount(() => {
  narrowMq?.removeEventListener('change', onNarrowChange)
  narrowMq = null
})

const props = defineProps<{
  doc?: PlanDocVO | null
}>()

const emit = defineEmits<{ print: []; present: [] }>()

/** 主题兜底：服务端没下发 themeDetail 时也得有颜色，否则整册渲染成透明 */
const FALLBACK: DocThemeVO = {
  key: 'A',
  name: '素白',
  desc: '',
  bg: PALETTE['ffffff'],
  surface: PALETTE['f7f8fa'],
  text: PALETTE['1f2328'],
  sub: PALETTE['6b7280'],
  accent: PALETTE['2f6f4e'],
  dark: false
}

const theme = computed<DocThemeVO>(() => props.doc?.themeDetail || FALLBACK)

/**
 * 停用的页不排进来：门店关掉「报价」就是为了不给客户看，排版里也不该留空位。
 *
 * 封面页也跳过：纸上需要封面，网页上不需要 —— 顶栏已经有方案名与客户，
 * 指标条已经交代了规模。留着就是一张大色块上三行小字，最像「没做完」的一块。
 * PDF 里封面照旧（见 coverPage）。
 */
const pages = computed(() =>
  (props.doc?.pages || []).filter((p) => p.enabled !== false && p.type !== 'cover')
)

/** 打印专用封面：屏幕上隐藏，window.print() 时作为第一张纸出现 */
const coverPage = computed(() => {
  const list = props.doc?.pages || []
  return list.find((p) => p.type === 'cover' && p.enabled !== false) || null
})
</script>

<style scoped>
/* ============ 舞台 ============ */
.sdk {
  padding: 28px 0 48px;
  background: var(--surface-stage);
}

.sdk__inner {
  width: 100%;
  max-width: 1200px;
  padding: 0 24px;
  margin: 0 auto;
}

.sdk__head {
  display: flex;
  gap: 16px;
  align-items: flex-end;
  justify-content: space-between;
  padding: 0 2px 18px;
}

.sdk__kicker {
  margin: 0 0 3px;
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.16em;
  color: var(--text-on-stage-dim);
  text-transform: uppercase;
}

.sdk__title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-on-stage);
}

.sdk__actions {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
}

/* 舞台上的按钮不用 Element 的浅色样式，它会和深底打架 */
.sdk__print,
.sdk__present {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 7px 14px;
  font-size: 12.5px;
  color: var(--text-on-stage);
  cursor: pointer;
  background: rgb(255 255 255 / 8%);
  border: 1px solid var(--surface-stage-edge);
  border-radius: 8px;
  transition: background-color 160ms ease;

  &:hover {
    background: rgb(255 255 255 / 14%);
  }
}

/* ============ 页面列表 ============ */
.sdk__list {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

/*
 * 16:9 —— 一页一屏。
 *
 * 用它而不是 A4 比例（1.414）有两个原因：
 *   ① 16:9 在显示器上是「刚好一屏」的比例，客户滚一次正好一页；
 *   ② 页内内容是 grid 铺满的，比例越宽，横向能放的卡片越多，越不容易空。
 * 打印时纸张也切成 16:9（见 @media print），所见即所得。
 */
/*
 * 纸面：屏幕上**完全融入页面底色**，不留白框
 *
 * 原来是 `background:var(--color-palette-ffffff) + 1px 边框 + 12px 圆角 + 大阴影`，
 * 在浅灰页面底色上就成了一块明显的「宽屏白框」—— 用户原话
 * 「总是有这样一个宽屏的背景框，不是完美融入到 web 底背景的，操作总是会出现，加载 web 界面也会出现，非常碍事」。
 *
 * 演示页要让客户看的是**户型图和灯光**，不是"一张纸放在桌上"。
 * 所以屏幕上去掉白底/边框/圆角/阴影，直接让内容坐在页面底色上。
 *
 * 打印必须保留白底（@media print 里单独恢复），否则灰色背景会被打出来、也费墨。
 */
.sdk__sheet {
  position: relative;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  background: transparent;
  border: none;
  border-radius: 0;
  box-shadow: none;
}

/*
 * 页面内容用绝对定位撑满。
 *
 * 不能直接把 DocPagePreview 当子元素：aspect-ratio 只是「首选尺寸」，
 * 内容比它高时盒子会被撑开，比例就废了（实测 6 行列表把页面撑到 800px，
 * 16:9 的 648 形同虚设）。绝对定位的元素不参与父级尺寸计算，
 * 父级严格按 16:9 定高，超出的内容由 overflow:hidden 裁掉。
 */
.sdk__frame {
  position: absolute;
  inset: 0;
}

/* 页号：半透明胶囊压在角落，不占版式 */
.sdk__no {
  position: absolute;
  right: 12px;
  bottom: 10px;
  padding: 1px 7px;
  font-size: 10px;
  font-variant-numeric: tabular-nums;
  color: var(--text-on-stage-dim);
  background: rgb(0 0 0 / 6%);
  border-radius: 999px;
}

/* 封面只在纸上出现 */
.sdk__sheet--print-cover {
  display: none;
}

/* ============ 窄屏 ============ */
@media screen and (width <= 860px) {
  .sdk {
    padding: 18px 0 32px;
  }

  .sdk__inner {
    padding: 0 12px;
  }

  .sdk__head {
    padding-bottom: 12px;
  }

  .sdk__list {
    gap: 12px;
  }

  /*
   * 手机上不锁 16:9：390 宽下 16:9 只有 219 高，一页纸的内容塞进去字会小到读不了。
   * 改成高度随内容，页面还是那张卡片，只是变高。
   * 此时 frame 必须回到流内 —— 父级高度由内容决定，绝对定位会塌成 0。
   */
  .sdk__sheet {
    aspect-ratio: auto;
    min-height: 0;
    border-radius: 10px;
  }

  .sdk__frame {
    position: relative;
    inset: auto;
  }
}

/* ============ 打印 ============ */
@media print {
  .sdk {
    padding: 0;
    background: none;
  }

  .sdk__inner {
    max-width: none;
    padding: 0;
  }

  .sdk__head {
    display: none !important;
  }

  .sdk__list {
    gap: 0;
  }

  /*
   * 一页一张纸。
   *
   * 纸张在 index.vue 的 @page 里定成 338×190mm（16:9）。
   * 页面盒子必须**比纸小一点**：留 2mm 给分页取整。
   * 高度写满 190mm 时，浏览器会认为这一页放不下，于是两页内容挤在一张纸上
   * （实测：设备清单的表格跑到户型页底下，且不报错）。
   *
   * 186 × 16/9 = 330.7mm，与 338mm 纸宽还差 7mm，居中排。
   */
  .sdk__sheet {
    width: 330.6mm;
    height: 186mm;
    max-width: 100%;
    aspect-ratio: auto;
    margin: 0 auto;
    break-after: page;
    border: 0;
    border-radius: 0;
    box-shadow: none;
  }

  .sdk__sheet--print-cover {
    display: block;
  }

  .sdk__sheet:last-child {
    break-after: auto;
  }

  /*
   * 打印时 frame 回到正常流。
   *
   * 绝对定位在分页场景下会让内部 100% 高度的 flex 布局算错 ——
   * 实测：内容全部挤在纸的上半，下半只剩主题底色（一页纸看着像没渲染完）。
   */
  .sdk__frame {
    position: static;
    height: 100%;
  }

  .sdk__no {
    display: none;
  }
}
</style>
