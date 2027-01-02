<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    交付册打印页（不套管理端布局）

    为什么要单独一个路由，而不是在编辑页里 window.print()：
    编辑页在管理端 Layout 里，打印时顶栏、页签、侧边栏会一起印上去；
    而且外壳是 height:100% + overflow:hidden，内容超过一屏会被整段裁掉且不报错。
    这两件事都在客户版 PDF 上踩过（0.3.12）。

    这里没有外壳：进来就是一张一张的页面，打印完关掉即可。
  -->
  <div class="docp">
    <div v-if="loading" class="docp__tip">正在准备册子…</div>
    <div v-else-if="errorText" class="docp__tip">{{ errorText }}</div>
    <div v-else-if="!doc?.pages?.length" class="docp__tip">这份方案还没有册子内容</div>

    <!-- 页列表单独包一层：后面还有操作条，直接用 :last-of-type 会匹配到操作条上，
         结果最后一页的分页符去不掉，生成 PDF 时会多一张空白页 -->
    <div class="docp__pages">
      <div v-for="page in printPages" :key="page.type" class="docp__page">
        <DocPagePreview :page="page" :theme="theme" :index="numbering.index[page.type]" :total="numbering.total" />
      </div>
    </div>

    <!-- 屏幕上给两个按钮，打印时不显示 -->
    <div class="docp__bar">
      <span>{{ doc?.versionNo ? 'V' + doc.versionNo : '' }} · {{ printPages.length }} 页</span>
      <el-button size="small" type="primary" @click="doPrint">打印 / 存为 PDF</el-button>
      <el-button size="small" @click="close">关闭</el-button>
      <!--
        说清楚怎么存成 PDF。门店和客户都问过「点打印之后选什么」：
        目标打印机选「另存为 PDF」、纸张横向、边距「无」。
        页面尺寸已经用 @page 固定成 16:9，所以边距必须选无，否则会缩。
      -->
      <span class="docp__hint">
        打印对话框里：目标打印机选「<b>另存为 PDF</b>」· 纸张「横向」· 边距「无」
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getPlanDoc, type DocThemeVO, type PlanDocVO } from '@/api/saas/plan/doc'
import { getSharedPlan } from '@/api/saas/plan/share'
import DocPagePreview from './DocPagePreview.vue'
import { pageNumbering } from './pageNumbering'

defineOptions({ name: 'SaasPlanDocPrint' })

const route = useRoute()
const loading = ref(true)
const doc = ref<PlanDocVO | null>(null)
const errorText = ref('')

const theme = computed<DocThemeVO>(
  () =>
    doc.value?.themeDetail || {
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
)

/** 只印启用的页：编辑页里关掉的页不该出现在纸上 */
const printPages = computed(() => (doc.value?.pages || []).filter((p) => p.enabled !== false))

/*
 * 页码口径：封面不编号，正文从 01 开始。
 * 与分享页册子（ShareDeck）、全屏演示（PlanReader）、编辑页预览保持一致 ——
 * 四处出口若各用一套序号，客户在网页上看到 01、打印出来却是 02，一眼就露。
 */
const numbering = computed(() => pageNumbering(doc.value?.pages || []))

const doPrint = () => window.print()

const close = () => window.close()

onMounted(async () => {
  /*
   * 两种进入方式：
   *   ?token=xxx  → 客户拿分享链接进来的，免登录，走公开接口
   *   ?id=xxx     → 门店在后台点「导出 PDF」，登录态，走内部接口
   *
   * 免登录这条路是必须的：客户在自己电脑上要存档，不能要求他登后台。
   * 公开接口返回的 VO 里本来就带 doc 字段（PlanSharePublicRespVO.doc），
   * 所以服务端不用新增任何接口。
   */
  const token = String(route.query.token || '')
  const planId = String(route.query.id || '')
  if (!token && !planId) {
    loading.value = false
    return
  }
  try {
    if (token) {
      const shared = await getSharedPlan(token)
      doc.value = (shared as any)?.doc || null
      if (!doc.value) throw new Error('这条分享链接里没有册子内容')
    } else {
      doc.value = await getPlanDoc(planId)
    }
  } catch (e: any) {
    errorText.value = e?.message || '打不开这份册子'
  } finally {
    loading.value = false
  }
  // 等页面渲染完再唤起打印；不等的话首屏是空白纸
  await nextTick()
  // 图片（户型底图）加载完再打印，否则那一页会缺图
  const images = Array.from(document.querySelectorAll<HTMLImageElement>('.docp__page img'))
  await Promise.all(
    images.map((img) =>
      img.complete
        ? Promise.resolve()
        : new Promise<void>((resolve) => {
            img.addEventListener('load', () => resolve(), { once: true })
            img.addEventListener('error', () => resolve(), { once: true })
            // 8 秒兜底：一直转圈比缺一张图更糟（户型底图在慢网络上确实会等很久）
            setTimeout(resolve, 8000)
          })
    )
  )
  /*
   * ?auto=0 关闭自动唤起打印。
   *
   * 必须留这个开关：headless 环境下 window.print() 会弹对话框并**阻塞**，
   * 之后调 Page.printToPDF 永远等不到返回 —— 这个「静默挂住」排查了很久，
   * 根因就在这一行，不是 CDP 的问题。程序化截图/打 PDF 时传 auto=0。
   */
  if (String(route.query.auto || '1') !== '0') {
    window.print()
  }
})
</script>

<style scoped>
.docp {
  padding: 0;
  margin: 0;
  background: var(--surface-page);
}

.docp__hint {
  font-size: 12px;
  color: var(--text-secondary);
}

.docp__tip {
  padding: 60px 24px;
  font-size: 14px;
  color: var(--text-secondary);
  text-align: center;
}

.docp__page {
  /* 16:9：和屏幕上、分享页里看到的比例一致。190 × 16/9 = 337.8mm */
  width: 337.8mm;
  height: 190mm;
  margin: 12px auto;
  overflow: hidden;
  background: var(--color-palette-ffffff);
  box-shadow: 0 2px 12px rgb(0 0 0 / 8%);
  page-break-after: always;
  break-after: page;
}

/* 最后一页不要再分页，否则 PDF 末尾会多一张空白纸 */
.docp__pages > .docp__page:last-child {
  page-break-after: auto;
  break-after: auto;
}

/* 屏幕上的操作条，打印时隐藏 */
.docp__bar {
  position: fixed;
  right: 20px;
  bottom: 20px;
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 10px 14px;
  font-size: 12px;
  color: var(--text-secondary);
  background: var(--surface-card);
  border: 1px solid var(--border-light);
  border-radius: 8px;
  box-shadow: 0 4px 16px rgb(0 0 0 / 10%);
}

@media print {
  .docp {
    background: var(--color-palette-ffffff);
  }

  .docp__bar {
    display: none !important;
  }

  .docp__page {
    margin: 0;
    box-shadow: none;
  }
}
</style>

<style>
/* @page 是全局规则，只能放非 scoped 块 */
@media print {
  /*
   * 16:9 纸张，与页面同比例。
   *
   * 用 A4（1.414）装 16:9 的内容，左右必然留白 —— 「PDF 里到处都是空白」的根源。
   * 338×190 = 1.779 ≈ 16:9，margin 0 是因为页面内容自带 40px 内边距。
   */
  @page {
    size: 338mm 190mm;
    margin: 0;
  }

  html,
  body,
  #app {
    height: auto !important;
    max-height: none !important;
    overflow: visible !important;
    background: var(--color-palette-ffffff) !important;
  }
}
</style>
