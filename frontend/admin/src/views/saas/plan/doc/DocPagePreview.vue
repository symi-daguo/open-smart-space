<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    交付册单页渲染

    管理端预览、客户分享页（ShareDeck）、打印页（print）、全屏演示（PlanReader）
    共用这一个组件 —— 改版式等于四个出口一起生效，所以这里只吃数据、不碰接口。

    三层结构对标参考版的：
      tokens       DocPagePreview.scss 里的 --dp-*（8pt 网格 / 5 档字号 / 四层配色）
      primitives   Header / MetricBand / BulletCards / GoldBar / Footer
      compositions 本文件按页型组合：有图 / 有指标 / 有要点 / 有金句 / 纯文字

    内页按「交付 PPT 的 16:9 版式」排，不按 A4 文档排：
      页眉（编号 + 页名 + 副标 + 强调色细线）
      → 大标题 + 限宽正文 → 指标数据条 / 数据块 / 要点卡 → 金句条 → 页脚（品牌 + 页码）
    有配图时右侧让出 40% 做整幅图列，没有配图就整列不给，内容区自己铺满。

    层次靠亮度差（纸面 < 弱面 < 白卡）+ 发丝线，不靠描边 —— 满页描边会变成表格。
  -->
  <div ref="fitRef" class="dp-fit" :class="{ 'is-canvas': canvas }" :style="themeVars">
    <section class="dp" :class="{ 'has-media': !isCover && !!page.imageUrl }" :style="{ '--dp-scale': scale }">
      <!-- 封面是另一套栅格，单独排；这里只负责把净化后的文案传下去 -->
      <DocPageCover v-if="isCover" :page="page" :view="view" :brand="brand" />

      <template v-else>
        <div class="dp__main">
          <DocPageHeader :seq="pageNo" :label="page.label" :sub="view.subtitle" />

          <div class="dp__head" :class="{ 'is-lead': isPlainText }">
            <h2 class="dp__title">
              <template v-for="(seg, i) in titleSegs" :key="i">
                <span v-if="i" class="dp__title-sep">｜</span>{{ seg }}
              </template>
            </h2>
            <!-- 纯文字页：左侧 accent 竖线 + 首行加粗，给整页一个重心（见 .dp__body.is-lead） -->
            <p v-if="view.body" class="dp__body" :class="{ 'is-lead': isPlainText }">{{ view.body }}</p>
          </div>

          <!-- 数字是这一页最强的视觉锚点，先于正文块出现 -->
          <DocMetricBand v-if="page.metrics?.length" :metrics="page.metrics" />

          <!-- 数据页的正文由服务端装配（空间/场景/设备/户型），文案页才是要点卡 -->
          <DocDataBlocks v-if="!page.editable" :page="page" :theme="theme" />
          <template v-else>
            <DocBulletCards v-if="view.bullets.length" :items="view.bullets" />
            <!-- quoteData 是报价页实时算出来的，交给 DocQuoteBlock 自己处理，不碰 -->
            <DocQuoteBlock v-if="page.quoteData" :data="page.quoteData" />
          </template>

          <DocGoldBar v-if="view.quote" :text="view.quote" />

          <DocPageFooter :brand="brand" :no="pageNoText" />
        </div>

        <figure v-if="page.imageUrl" class="dp__media">
          <!-- 过一道归一化：库里存的是上传时的绝对地址，客户在外面打开会指向他自己的机器 -->
          <img :src="assetUrl(page.imageUrl)" alt="" />
          <figcaption>{{ MEDIA_CAPTION }}</figcaption>
        </figure>
      </template>
    </section>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import DocBulletCards from './DocBulletCards.vue'
import DocDataBlocks from './DocDataBlocks.vue'
import DocGoldBar from './DocGoldBar.vue'
import DocMetricBand from './DocMetricBand.vue'
import DocPageCover from './DocPageCover.vue'
import DocPageFooter from './DocPageFooter.vue'
import DocPageHeader from './DocPageHeader.vue'
import DocQuoteBlock from './DocQuoteBlock.vue'
import type { DocPageVO, DocThemeVO } from '@/api/saas/plan/doc'
import { assetUrl } from '@/utils/assetUrl'
import { useBrandStore } from '@/store/modules/brand'
import { customerText } from './preflight'

defineOptions({ name: 'DocPagePreview' })

const props = withDefaults(
  defineProps<{
    page: DocPageVO
    theme: DocThemeVO
    /** 编辑态显示讲解稿；客户阅读与 PDF 不显示 */
    showNarration?: boolean
    /** 0-based 页序号：调用方在 v-for 里传下标，页眉编号与页脚页码才有值 */
    index?: number
    /** 整本页数：传了页脚才写 "03 / 09" */
    total?: number
    /**
     * 16:9 设计画布模式（v1.0.9）
     *
     * 页面版式按 1280×720 固定 px 排版；装进比它窄的容器（分享页册子 1152 宽、
     * 交付册编辑预览约 994 宽）时，内容会按原字号撑高，把页脚顶出 16:9 的框。
     * 打开后内层按 1280×720 定宽、整体 transform 缩放（同 PlanReader 的 scale-to-fit），
     * 任何容器宽度下版式与 PDF 完全一致。窄屏（≤860px）和打印仍走原来的流式版式。
     */
    canvas?: boolean
  }>(),
  { showNarration: false, canvas: false }
)

/** 画布缩放：容器宽度 / 1280，随容器尺寸变化实时更新 */
const DESIGN_W = 1280
const DESIGN_H = 720
const fitRef = ref<HTMLElement | null>(null)
const scale = ref(1)
let fitObserver: ResizeObserver | null = null

function updateScale() {
  const el = fitRef.value
  if (!props.canvas || !el) return
  const w = el.clientWidth
  const h = el.clientHeight
  if (w > 0 && h > 0) {
    scale.value = Math.min(w / DESIGN_W, h / DESIGN_H)
  }
}

onMounted(() => {
  updateScale()
  if (typeof ResizeObserver !== 'undefined' && fitRef.value) {
    fitObserver = new ResizeObserver(updateScale)
    fitObserver.observe(fitRef.value)
  }
})

onBeforeUnmount(() => {
  fitObserver?.disconnect()
  fitObserver = null
})

watch(
  () => props.canvas,
  () => nextTick(updateScale)
)

/** 配图列的说明条：不编造页面专属文案，统一说明这是参考场景 */
const MEDIA_CAPTION = '场景参考 · 以实际交付为准'

/**
 * 单页渲染拿不到整本，序号只能从页对象上取；后端没下发就留空，
 * 页眉改用竖条占位、页脚改用页名 —— 不硬编一个可能对不上的数字。
 */
type SeqPage = DocPageVO & {
  index?: number
  pageNo?: number | string
  total?: number
  pageTotal?: number
}

const isCover = computed(() => props.page.type === 'cover')

const brandStore = useBrandStore()
/** 品牌名走品牌配置（打印页/分享页启动时都加载过），兜底是册子的自称，不写死门店名 */
const brand = computed(() => brandStore.config?.brandName || '方案交付册')

/**
 * 主题 → CSS 变量（tokens 层）
 *
 * 挂在组件根上而不是全局：同一页里可能并排预览两套主题，全局变量会互相覆盖。
 *
 * 四层配色：纸面（--dp-paper）< 弱面（--dp-weak）< 卡片（--dp-card）+ 强调（--dp-accent）。
 * 深色主题走单独一套映射：卡片直接用主题自带的 surface（比底色提亮一档），
 * 不再往底色里混白 —— 混白会让深色发灰，这是实测踩过的。
 */
const themeVars = computed(() => {
  const t = props.theme
  const dark = !!t.dark
  /* 纸面：浅色主题把强调色压到 8% 混进底色，得到一层同色系的浅纸；深色直接用底色 */
  const paper = dark ? t.bg : `color-mix(in srgb, ${t.bg} 92%, ${t.accent})`
  /* 卡片：浅色纯白；深色用主题 surface（palette-14171a → palette-1e2226 那一档） */
  const card = dark ? t.surface : PALETTE['ffffff']

  return {
    '--dp-paper': paper,
    '--dp-card': card,
    /* 弱面：指标数据条的底色，比纸面亮/比卡片深的一档 */
    '--dp-weak': dark
      ? `color-mix(in srgb, ${t.accent} 12%, ${card})`
      : `color-mix(in srgb, ${t.accent} 6%, ${PALETTE['ffffff']})`,
    /* 序号块底：只要一点点强调色，数字本身才是重点 */
    '--dp-accent-soft': dark
      ? `color-mix(in srgb, ${t.accent} 20%, ${card})`
      : `color-mix(in srgb, ${t.accent} 10%, ${PALETTE['ffffff']})`,
    /* 金句条底：与纸面同族、再深一档 */
    '--dp-inset': dark
      ? `color-mix(in srgb, ${t.accent} 10%, ${t.bg})`
      : `color-mix(in srgb, ${t.accent} 5%, ${paper})`,
    '--dp-text': t.text,
    '--dp-sub': t.sub,
    '--dp-accent': t.accent,
    /* 页眉/数据条的分隔线：浅色带一点强调色，深色带一点文字色（纯 accent 在深底上会发光） */
    '--dp-line': dark
      ? `color-mix(in srgb, ${t.text} 16%, transparent)`
      : `color-mix(in srgb, ${t.accent} 24%, transparent)`,
    /* 发丝线：打印时给卡片/页脚保边界，屏幕上几乎看不见 */
    '--dp-rule': dark
      ? `color-mix(in srgb, ${t.text} 20%, transparent)`
      : `color-mix(in srgb, ${t.text} 12%, transparent)`,
    '--dp-shadow': dark
      ? '0 1px 2px rgb(0 0 0 / 45%)'
      : '0 1px 2px rgb(0 0 0 / 5%), 0 8px 20px rgb(0 0 0 / 4%)',
    '--dp-shadow-soft': dark ? '0 1px 2px rgb(0 0 0 / 35%)' : '0 1px 2px rgb(0 0 0 / 5%)'
  }
})

/**
 * 客户可见文本统一净化一次。
 *
 * 四个出口各写一遍必然漏一处，而漏掉的那处往往正是客户直接看到的页面。
 * 模板里所有文案插值统一从 view 取；quoteData 交给 DocQuoteBlock 自己处理，
 * 结构化数据里的裸数字、面积、点位一概不动。
 */
const view = computed(() => {
  const p = props.page
  return {
    heading: customerText(p.heading || ''),
    subtitle: customerText(p.subtitle || ''),
    body: customerText(p.body || ''),
    quote: customerText(p.quote || ''),
    bullets: (p.bullets || []).map((b) => customerText(b)).filter(Boolean)
  }
})

/**
 * 标题按「｜」切成两段，分隔符单独染强调色
 *
 * 对标参考版：主张句里的分隔符用 accent 断开，
 * 一个字符的彩色比整行变色克制，又让标题有两段节奏。
 */
const titleSegs = computed(() => (view.value.heading || props.page.label).split(/[｜|]/))

/**
 * 纯文字页：既没有配图，也没有指标/要点/报价/数据块 —— 整页只有标题与一段正文。
 * 这种页最容易被看成「白纸堆字」，正文要换成带强调竖线的引导版式。
 */
const isPlainText = computed(() => {
  const p = props.page
  return (
    p.editable === true &&
    !p.imageUrl &&
    !p.metrics?.length &&
    !p.quoteData &&
    !view.value.bullets.length &&
    !!view.value.body
  )
})

/**
 * 页眉编号：优先用调用方传进来的序号（v-for 下标），
 * 其次看页对象自带字段（后端将来下发 index/pageNo 时自动生效）。
 * 两者都没有就留空 —— 不硬编一个可能对不上的数字。
 */
const pageNo = computed(() => {
  const p = props.page as SeqPage
  const n = props.index != null ? props.index + 1 : p.index ?? p.pageNo
  return n == null || n === '' ? '' : String(n).padStart(2, '0')
})

/** 页脚页码：有总数才写 "03 / 09"；连序号都没有就用页名 */
const pageNoText = computed(() => {
  if (!pageNo.value) {
    return props.page.label
  }
  const p = props.page as SeqPage
  const total = props.total ?? p.total ?? p.pageTotal
  return total ? `${pageNo.value} / ${String(total).padStart(2, '0')}` : pageNo.value
})
</script>

<style lang="scss" scoped src="./DocPagePreview.scss"></style>
