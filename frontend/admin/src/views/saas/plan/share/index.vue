<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="sp" :class="{ 'has-receipt': receiptBarVisible }">
    <!-- 加载中：客户点开链接先要看到「在加载」，空白页会以为链接坏了 -->
    <div v-if="loading" class="sp-state">
      <Icon icon="mdi:loading" :size="26" class="sp-spin" />
      <p>正在打开方案…</p>
    </div>

    <!-- 打不开：错误信息本身就是后端写好的人话，不要包一层「请求失败」 -->
    <div v-else-if="error" class="sp-state">
      <Icon icon="mdi:link-off" :size="34" />
      <h2>{{ error }}</h2>
      <p class="sp-state__hint">把这条提示截图发给你的设计师，他会重新发一份链接。</p>
    </div>

    <template v-else-if="data">
      <header class="sp-head">
        <div class="sp-head__title">
          <h1>{{ planName }}</h1>
          <p>
            <span v-if="customerName">客户 {{ customerName }}</span>
            <span>{{ summaryLine }}</span>
            <span v-if="!allowDevice" class="sp-head__demo">演示预览</span>
            <span v-if="receiptConfirmed" class="sp-head__confirmed">
              <Icon icon="mdi:check-decagram" :size="13" class="mr-2px" />客户已确认
            </span>
          </p>
        </div>
        <div class="sp-head__actions">
          <!-- 沉浸式全屏演示：矢量控制台 + 能力驱动实体卡 + HA 下发 -->
          <el-button size="small" type="primary" @click="openImmersive">
            <Icon icon="mdi:fullscreen" class="mr-4px" />
            全屏演示
          </el-button>
          <el-button size="small" @click="toggleView">
            <Icon :icon="viewMode === 'iso' ? 'mdi:floor-plan' : 'mdi:cube-outline'" class="mr-4px" />
            {{ viewMode === 'iso' ? '俯视图' : '立体图' }}
          </el-button>
          <el-button size="small" @click="printSheet">
            <Icon icon="mdi:printer-outline" class="mr-4px" />
            导出 PDF
          </el-button>
          <el-button size="small" @click="readerOpen = true">
            <Icon icon="mdi:presentation-play" class="mr-4px" />
            交互 PPT
          </el-button>
          <el-button size="small" :loading="pptxExporting" @click="downloadPptxFromHeader">
            <Icon v-if="!pptxExporting" icon="mdi:file-powerpoint-box" class="mr-4px" />
            下载 PPT
          </el-button>
          <el-button size="small" @click="copyLink">
            <Icon icon="mdi:link-variant" class="mr-4px" />
            复制分享链接
          </el-button>
          <el-button size="small" @click="downloadScript">
            <Icon icon="mdi:file-document-outline" class="mr-4px" />
            下载讲稿
          </el-button>
          <DemoVisualPanel v-model:dim="dim" v-model:glow="glow" />
        </div>
      </header>

      <ShareStatsBar
        :floor-count="floorplans.length"
        :room-count="roomCount"
        :item-count="allItems.length"
        :device-count="deviceCount"
        :scene-count="scenes.length"
        :area-sqm="areaSqm"
      />

      <!-- 演示区：桌面浮场景条，手机场景条落到画布下方（浮着会盖住户型图下半截） -->
      <div class="sp-stage">
        <div class="sp-stage__canvas">
          <ShareStage
            :base-map-url="stageBaseMap"
            :dim="dim"
            :glow="glow"
            ref="stageRef"
            :floorplans="floorplans"
            :active-floorplan-id="activeFloorplanId"
            :view-mode="viewMode"
            :items="items"
            :walls="walls"
            :active-item="activeItem"
            :allow-device="allowDevice"
            :share-token="token"
            :device-update-handler="onDeviceChanged"
            @pick="onPick"
            @pick-floor="pickFloor"
            @close-item="activeItemId = null"
            @device-changed="onDeviceChanged"
          />
        </div>
        <ShareSceneBar
          v-if="scenes.length"
          :scenes="scenes"
          :active-id="activeSceneId"
          :playing="playing"
          :progress="progress"
          :has-played="hasPlayed"
          @play="onPlay"
          @reset="onReset"
        />
      </div>

      <!--
        报价清单：户型图正下方

        客户看完效果第一句一定是「多少钱」。原来只有册子第 8 页写一句
        「以正式报价单为准」，滚到底也看不到数 —— 那这份方案白做。
        直接摆在演示区下面，看完效果往下滑一眼就是钱。
      -->
      <ShareQuote :plan="data?.plan" :quote-data="quoteData" :allow-price="data?.allowPrice" />

      <!-- 册子：整本纵向排开，和打印出来的 PDF 是同一份数据 -->
      <ShareDeck :doc="doc" @print="printSheet" @present="readerOpen = true" />

      <!--
        客户回执条（1.0.10）：确认方案 / 有疑问 / 想调整方案 / 预约沟通
        固定底部，滚动到哪都能点；回执落 to plan_share_receipt，管理端「分享给客户」弹窗可见，
        外部 Agent 可通过 MCP 工具 plan.share.receipt.list / plan.share.receipt.stats 拉取。
        全屏交互 PPT（PlanReader）打开时隐藏，避免盖在演示舞台上。
      -->
      <ShareReceipt
        v-if="!readerOpen"
        v-model:confirmed="receiptConfirmed"
        :token="token"
        :plan-name="planName"
        :confirm-time="data?.confirmTime || null"
        @submitted="onReceiptSubmitted"
      />

      <footer class="sp-foot">
        <span>{{ brandName || '智能家居服务商' }} · 本方案由设计师使用平台生成</span>
        <span>实际配置与报价以门店方案师现场确认为准</span>
      </footer>

      <!-- 没有册子时退回实时清单打印：总比点了「导出 PDF」什么都没出来好 -->
      <SharePrintSheet
        v-if="!hasDeck"
        :data="data"
        :brand-name="brandName"
        :floor-name="activeFloorplanName"
      />

      <!-- 交互 PPT：全屏 16:9 舞台，交付册页 + 每层 3D 实景交互页 -->
      <PlanReader
        v-if="readerOpen"
        ref="readerRef"
        :pages="deckPages"
        :theme="deckTheme"
        :plan-name="planName"
        :plan="data?.plan"
        :scenes="scenes"
        :entity-item-map="data?.entityItemMap || {}"
        :token="token"
        :allow-device="allowDevice"
        :mode="data?.mode || 1"
        @device-change="onTwinDeviceChanged"
        @page-change="onReaderPageChange"
        @close="readerOpen = false"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getSharedPlan, submitShareActivity, type SharedPlanVO, type SharedScene } from '@/api/saas/plan/share'
import { useSharePlayer } from '../viewer/useSharePlayer'
import { buildSceneOverrides } from '../viewer/scenePlayer'
import { useDemoVisual } from '../viewer/useDemoVisual'
import DemoVisualPanel from '../viewer/DemoVisualPanel.vue'
import ShareStatsBar from './ShareStatsBar.vue'
import ShareStage from './ShareStage.vue'
import { assetUrl } from '@/utils/assetUrl'
import ShareSceneBar from './ShareSceneBar.vue'
import ShareDeck from './ShareDeck.vue'
import ShareQuote from './ShareQuote.vue'
import ShareReceipt from './ShareReceipt.vue'
import SharePrintSheet from './SharePrintSheet.vue'
import PlanReader from './PlanReader.vue'
import type { DocPageVO, DocThemeVO } from '@/api/saas/plan/doc'
import { customerText } from '../doc/preflight'
import { ElMessage } from 'element-plus'

defineOptions({ name: 'SaasPlanShare' })

const route = useRoute()
const token = computed(() => String(route.params.token || ''))

/** 演示视觉参数（底图暗度 / 图标亮度），三页共用 localStorage 偏好 */
const { dim, glow } = useDemoVisual()

const data = ref<SharedPlanVO | null>(null)
const loading = ref(true)
const error = ref('')
/** 1.0.10 客户回执：是否已确认（来自公开数据 confirmed，提交成功后即时更新） */
const receiptConfirmed = ref(false)
const receiptBarVisible = computed(() => Boolean(data.value) && !error.value && !loading.value)
const onReceiptSubmitted = (resp: { confirmed?: boolean; confirmTime?: string | null }) => {
  receiptConfirmed.value = Boolean(resp?.confirmed)
  if (data.value) {
    data.value.confirmed = Boolean(resp?.confirmed)
    if (resp?.confirmTime) data.value.confirmTime = resp.confirmTime
  }
}
/**
 * 默认视角
 *
 * 桌面给等轴测（有立体感、卖相好）；手机竖屏给俯视 ——
 * 斜视在 390 宽里会把图形再压扁一层，22 个点位挤成一团看不清。
 */
/*
 * 默认正面（俯视），不是斜视。
 *
 * 客户打开链接第一眼要看到的是「户型平面图」—— 斜视是等轴测投影，机身是菱形，
 * 四周必然留一圈空白，而且房间形状被压扁，客户反而看不懂。
 * 斜视留给需要立体感的演示，切换按钮就在右上。
 */
const viewMode = ref<'top' | 'iso'>('top')
const activeFloorplanId = ref<any>(null)
/**
 * 当前选中的点位
 *
 * <p><b>必须按 id 实时从 items 里取，不能存「点击瞬间的对象」</b>：
 * 客户在卡片上改开关后，新状态写进播放器的 overrides，items 会变；
 * 如果这里存的是旧对象快照，卡片就一直显示打开前的状态 ——
 * 实测出现了「开关是蓝色开着，状态却写着关」的自相矛盾。
 */
const activeItemId = ref<any>(null)
const activeItem = computed(() => {
  if (activeItemId.value == null) {
    return null
  }
  return items.value.find((it: any) => String(it.id) === String(activeItemId.value)) || null
})
const hasPlayed = ref(false)

/**
 * 报价汇总：直接取册子报价页的 quoteData
 *
 * <p>和门店正式报价单同源（都来自 plan_main），前端不重算 ——
 * 重算过一遍就等于有两个金额口径，迟早对不上。
 */
const quoteData = computed(() => {
  const pages = doc.value?.pages || []
  const page = pages.find((p: any) => p.type === 'quote')
  return page?.quoteData || null
})
const stageRef = ref<any>()
/** 品牌名由 index.html 注入的租户品牌取，没有就用公司名兜底（不写死 Logo） */
const brandName = ref('')

const { overrides, activeSceneId, playing, progress, play, reset, itemsWithOverrides } = useSharePlayer(data)

const planName = computed(() => data.value?.plan?.planName || '智能家居方案')
const customerName = computed(() => data.value?.plan?.customerName || '')
const allowDevice = computed(() => Boolean(data.value?.allowDevice))
const scenes = computed(() => data.value?.scenes || [])
const doc = computed(() => data.value?.doc || null)
const hasDeck = computed(() => Boolean(doc.value?.pages?.length))

/** 交互 PPT 开关（与 openImmersive 的设备控制台是两条独立入口） */
const readerOpen = ref(false)
const readerRef = ref<any>(null)
const pptxExporting = ref(false)

/** 交互 PPT 里控制 3D 设备后，同步回分享页 overrides 与底层方案数据 */
const onTwinDeviceChanged = (payload: { itemId: string; visual: any }) => {
  if (!payload?.itemId || !payload.visual) return
  overrides.value[String(payload.itemId)] = payload.visual
  for (const fp of floorplans.value) {
    for (const it of fp.items || []) {
      if (String(it.id) === String(payload.itemId)) {
        it.deviceVisual = { ...(it.deviceVisual || {}), ...payload.visual }
      }
    }
  }
}

/** 顶栏「下载 PPT」：打开交互 PPT 抓取 3D 画面快照后导出，成功即自动收起 */
const downloadPptxFromHeader = async () => {
  if (pptxExporting.value) return
  pptxExporting.value = true
  readerOpen.value = true
  await nextTick()
  try {
    const ok = await readerRef.value?.downloadPptx?.()
    if (ok) readerOpen.value = false
  } finally {
    pptxExporting.value = false
  }
}

/** 主题兜底：与 ShareDeck 完全同一套，服务端没下发 themeDetail 时也得有颜色 */
const FALLBACK_THEME: DocThemeVO = {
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

/** 演示页序：与 ShareDeck.vue 完全相同的过滤（停用页、封面都不排进来） */
const deckPages = computed<DocPageVO[]>(() =>
  (doc.value?.pages || []).filter((p) => p.enabled !== false && p.type !== 'cover')
)
const deckTheme = computed<DocThemeVO>(() => doc.value?.themeDetail || FALLBACK_THEME)
const floorplans = computed(() => data.value?.plan?.floorplans || [])

/**
 * 画布底图：优先用装修渲染图，没有才用线稿
 *
 * 两者是同一张图生成的，坐标一致，所以房间、墙体、点位照旧叠在上面。
 * 深色主题配深色版，浅色配浅色版 —— 客户看到的图和册子里的图是同一套。
 */
const stageBaseMap = computed(() => {
  const fp = activeFloorplan.value
  if (!fp) {
    return ''
  }
  const dark = Boolean(data.value?.doc?.themeDetail?.dark)
  const pick = dark ? fp.renderImageDark || fp.renderImageLight : fp.renderImageLight || fp.renderImageDark
  return assetUrl(pick)
})
const allItems = computed(() => itemsWithOverrides(floorplans.value.flatMap((f) => f.items || [])))

/** 场景动作按 entityId 落到点位：先用映射表换 itemId，再按 id 找点位 */
const sceneItemMap = computed(() => {
  const m = new Map<string, any>()
  floorplans.value.flatMap((f) => f.items || []).forEach((it: any) => m.set(String(it.id), it))
  return m
})

const activeFloorplan = computed(
  () =>
    floorplans.value.find((f) => String(f.id) === String(activeFloorplanId.value)) ||
    floorplans.value[0] ||
    null
)
const items = computed(() => itemsWithOverrides(activeFloorplan.value?.items || []))
const walls = computed(() =>
  (data.value?.plan?.walls || []).filter(
    (w: any) => String(w.floorplanId) === String(activeFloorplan.value?.id)
  )
)
const activeFloorplanName = computed(() => activeFloorplan.value?.name || '')

/** 顶栏副标题：楼层与点位是最常用的两个规模指标，别再让客户数统计条 */
const summaryLine = computed(() => `${floorplans.value.length} 层 · ${allItems.value.length} 个点位`)

const roomCount = computed(() =>
  floorplans.value.reduce((sum, f) => sum + (f.rooms?.length || 0), 0)
)
/** 设备按 deviceId 去重：同型号放 4 处是 4 个点位、1 台设备 */
const deviceCount = computed(
  () => new Set(allItems.value.map((it: any) => it.deviceId).filter(Boolean)).size
)
const areaSqm = computed(() =>
  floorplans.value.reduce(
    (sum, f) =>
      sum + (f.rooms || []).reduce((s: number, r: any) => s + (Number(r.areaSqm) || 0), 0),
    0
  )
)

const load = async () => {
  if (!token.value) {
    error.value = '链接不完整，缺少分享标识'
    loading.value = false
    return
  }
  try {
    data.value = await getSharedPlan(token.value)
    receiptConfirmed.value = Boolean(data.value?.confirmed)
    /*
     * 自动演示一档场景。
     *
     * 为什么：方案里的灯初始都是关的，客户点开链接第一眼是一张**灰图** ——
     * 看不出「这是智能照明」，更不知道下面那排场景能点。
     * 先播一档暖光的，客户一进来就看到「一个亮着的家」，再自己换别的。
     *
     * 选「回家模式」而不是最亮的：回家有动线（玄关→客厅→灯带渐次亮起），
     * 那 1 秒多的先后顺序比「啪一下全亮」更像真实的家。
     */
    autoDemo(data.value?.scenes || [])
    // 首次进入上报一次 page（第 1 页）；之后翻页由 PlanReader 的 page-change 钩子上报
    if (!pageReported) {
      pageReported = true
      reportPage(1)
    }
  } catch (e: any) {
    // 后端 msg 已经是给客户看的话，直接用
    error.value = e?.message || '链接打不开'
  } finally {
    loading.value = false
  }
}

// ==================== 活动上报（page / dwell，静默失败） ====================

let pageReported = false
let dwellStart = Date.now()
let currentPage = 1

/** 结算上一段停留：短于 500ms 忽略，避免翻页抖动产生碎数据 */
const flushDwell = () => {
  const dwellMs = Date.now() - dwellStart
  if (dwellMs >= 500) {
    void submitShareActivity(token.value, { type: 'dwell', pageNo: currentPage, dwellMs })
  }
}

const reportPage = (pageNo: number) => {
  currentPage = pageNo
  flushDwell()
  dwellStart = Date.now()
  void submitShareActivity(token.value, { type: 'page', pageNo })
}

const onReaderPageChange = (pageNo: number) => reportPage(pageNo)

const onVisibilityChange = () => {
  const state: string = document.visibilityState
  if (state === 'hidden' || state === 'prerender') {
    flushDwell()
  } else if (state === 'visible') {
    dwellStart = Date.now()
  }
}

const onPageHide = () => flushDwell()

const onPick = (item: any) => {
  activeItemId.value = item?.id ?? null
}

const pickFloor = (id: any) => {
  activeFloorplanId.value = id
  activeItemId.value = null
  stageRef.value?.fit?.()
}

const toggleView = () => {
  viewMode.value = viewMode.value === 'iso' ? 'top' : 'iso'
}

/**
 * 沉浸式全屏演示页（public/immersive/index.html）
 *
 * 同一个 token，页面自己拉公开方案数据，渲染成全屏矢量控制台：
 * 左侧房间栏 / 居中户型底图 / 圆形实体点位 / 点击浮出能力驱动卡片 / 底部场景胶囊。
 * 设备下发走同一个 public/{token}/control，免登录、和分享页共用一套 HA 链路。
 */
const openImmersive = () => {
  const base = String(import.meta.env.VITE_BASE_PATH || '/').replace(/\/$/, '')
  const url = `${base}/immersive/index.html?token=${encodeURIComponent(token.value)}`
  window.open(url, '_blank', 'noopener')
}

/** 本地日期：toISOString() 在东八区会差一天，用本地年月日拼 */
const localDate = () => {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/** 复制当前分享链接，剪贴板被拒时把链接摊开让客户手动复制 */
const copyLink = async () => {
  try {
    await navigator.clipboard.writeText(window.location.href)
    ElMessage.success('分享链接已复制')
  } catch {
    ElMessage.warning(`浏览器不允许自动复制，请手动复制地址栏链接：${window.location.href}`)
  }
}

/**
 * 下载讲稿：直接由册子页数据生成 .md，和演示 / PDF 同一份内容
 *
 * <p>这里是客户可见的**第 5 个文案出口**（另外四个：管理端预览 / ShareDeck / 打印页 / PlanReader）。
 * 所以必须和它们走同一套口径，否则「页面洗干净的内部语句」会从下载的 md 里漏出去：
 *   - 跳过 `enabled === false` 的停用页（门店已关掉，不该出现在讲稿里）；
 *   - 逐字段过 `customerText()`，剔除「待确认 / 暂无 / TBD」这类没做完的话。
 * 价格不用在这里处理：公开接口下发的 doc 已经过 PlanShareDataBuilder#stripPrices。
 */
const downloadScript = () => {
  const pages = (data.value?.doc?.pages || []).filter((p: DocPageVO) => p.enabled !== false)
  const lines: string[] = [`# ${planName.value}`, '']
  pages.forEach((page: DocPageVO) => {
    const heading = customerText(page.heading || page.label || '')
    if (heading) lines.push(`## ${heading}`)
    const subtitle = customerText(page.subtitle || '')
    if (subtitle) lines.push(subtitle)
    const bullets = (page.bullets || []).map((b) => customerText(b)).filter(Boolean)
    bullets.forEach((b) => lines.push(`- ${b}`))
    const body = customerText(page.body || '')
    if (body) lines.push(body)
    lines.push('')
  })
  const blob = new Blob([lines.join('\n')], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const safeName = planName.value.replace(/[\\/:*?"<>|]/g, '_')
  const a = document.createElement('a')
  a.href = url
  a.download = `${safeName}-讲稿-${localDate()}.md`
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

/**
 * 自动演示：优先回家，其次温馨，再退到第一个有动作的场景
 *
 * <p>只播一次（`autoPlayed` 挡住），客户手动切过之后不再抢。
 */
let autoPlayed = false
/** 自动演示的延时器：用户先动手就取消，否则 900ms 后它会把用户选的场景顶掉 */
let autoTimer: number | null = null

const autoDemo = (scenes: SharedScene[]) => {
  if (autoPlayed || !scenes.length) {
    return
  }
  autoPlayed = true
  const pick =
    scenes.find((s) => (s.name || '').includes('回家') && (s.actions || []).length) ||
    scenes.find((s) => (s.name || '').includes('温馨') && (s.actions || []).length) ||
    scenes.find((s) => (s.actions || []).length)
  if (pick) {
    // 稍等一下让户型图和底图先渲染完，否则动画在前一帧就开始、客户看不到
    autoTimer = window.setTimeout(() => {
      autoTimer = null
      onPlay(pick, true)
    }, 900)
  }
}

/**
 * 客户手动操作了设备：把后端回读的状态写进播放器的 overrides
 *
 * <p>写 overrides 而不是直接改 data —— 播放器渲染时就是用 overrides 覆盖原始数据，
 * 从这一个口子进去，画布、卡片、场景条看到的是同一份状态，不会出现「卡片变了图没变」。
 * 切场景时 overrides 会被整批替换，符合「场景优先」的语义。
 */
const onDeviceChanged = (payload: { itemId: any; visual: any }) => {
  if (!payload?.itemId || !payload.visual) {
    return
  }
  overrides.value[String(payload.itemId)] = payload.visual
}

const onPlay = (scene: SharedScene, isAuto = false) => {
  /*
   * 用户先动手就把自动演示取消掉。
   *
   * 实测：打开链接后自动播「回家模式」（延时 900ms 触发），客户在这 900ms 内
   * 点「睡眠模式」—— 自动播放的定时器照样会跑，把刚点亮的睡眠画面又顶回全亮，
   * 表现就是「点了没反应 / 睡眠还是亮着」。
   */
  if (!isAuto && autoTimer !== null) {
    window.clearTimeout(autoTimer)
    autoTimer = null
  }
  hasPlayed.value = true
  play(scene)
  /*
   * 排程只负责进度条，画面立刻落终态。
   *
   * 实测逐条 setTimeout 不可靠（睡眠模式 24 条只生效 1 条），所以点下去就按
   * actions 算一遍终态直接铺上；灯渐亮、窗帘滑动由元素自己的 CSS transition 承担。
   * play() 内部会先清空 overrides，所以这一句必须放在 play() 之后。
   */
  const built = buildSceneOverrides(
    scene.actions || [],
    data.value?.entityItemMap || {},
    sceneItemMap.value
  )
  if (Object.keys(built).length) {
    overrides.value = { ...overrides.value, ...built }
  }
}

const onReset = () => {
  reset()
  hasPlayed.value = false
}

/**
 * 导出 PDF
 *
 * <p>用浏览器打印而不是引 jsPDF：矢量输出、文字可选中、中文字体不用自己嵌，
 * 客户拿到的就是「文件 → 打印 → 存为 PDF」这条他熟悉的路径。
 *
 * <p>打印前切俯视图：立体视角的 transform 打出来是糊的，俯视才是标准平面图。
 * 等 350ms 是给它跑完视角过渡，否则截图会停在中间角度。
 * 有册子时打印的是册子（@media print 里已隐藏概览带与演示区）。
 */
/**
 * 等所有图片与字体就绪再打印。
 *
 * <p>册子里的户型图 / 页型配图是真 &lt;img&gt;，图片没加载完就 window.print()
 * 会印出空白块；字体没就绪会回退成系统字。8s 超时兜底，避免某张图 404
 * 把打印按钮永久卡死。照搬参考项目 PlanPrintView 的做法。
 */
const waitForPrintAssets = () => {
  const imgs = Array.from(document.images)
  const waits = imgs.map((im) =>
    im.complete
      ? Promise.resolve()
      : new Promise<void>((res) => {
          // 用 addEventListener 而不是写 im.onload：别覆盖别处挂上去的处理器
          im.addEventListener('load', () => res(), { once: true })
          im.addEventListener('error', () => res(), { once: true })
        })
  )
  let timer = 0
  const timeout = new Promise<void>((res) => {
    timer = window.setTimeout(res, 8000)
  })
  return Promise.race([Promise.all(waits), timeout])
    .then(() => document.fonts?.ready)
    .catch(() => undefined)
    .then(() => {
      window.clearTimeout(timer)
      // 等图 / 字体就绪后再留一帧给浏览器完成布局，否则第一页可能是空白
      return new Promise<void>((res) => window.setTimeout(res, 350))
    })
}

const printSheet = async () => {
  const previous = viewMode.value
  activeItemId.value = null
  viewMode.value = 'top'
  // 先切俯视图等 350ms，给它跑完视角过渡，否则截图会停在中间角度
  await new Promise((resolve) => setTimeout(resolve, 350))
  try {
    await waitForPrintAssets()
    window.print()
  } finally {
    // 打印对话框关掉后再恢复。Safari 的 print 是异步的，所以放在 finally 而不是 then
    setTimeout(() => {
      viewMode.value = previous
    }, 200)
  }
}

/*
 * 解锁页面滚动。
 *
 * 管理端外壳是 html/body/#app 全部 height:100% + overflow:hidden（后台页面都是单屏工具），
 * 但分享页是**给客户看的长文档**：上面演示区、下面是 9 页册子，必须能往下翻。
 * 挂载时给 body 加一个标记放开，离开时去掉 —— 不影响后台其他页面的单屏布局。
 */
const SCROLL_CLASS = 'sp-scroll-open'
onMounted(() => {
  document.body.classList.add(SCROLL_CLASS)
  document.documentElement.classList.add(SCROLL_CLASS)
  document.addEventListener('visibilitychange', onVisibilityChange)
  window.addEventListener('pagehide', onPageHide)
})
onBeforeUnmount(() => {
  document.body.classList.remove(SCROLL_CLASS)
  document.documentElement.classList.remove(SCROLL_CLASS)
  document.removeEventListener('visibilitychange', onVisibilityChange)
  window.removeEventListener('pagehide', onPageHide)
})

onMounted(async () => {
  brandName.value = document.title?.split('-')[0]?.trim() || ''
  await load()
  activeFloorplanId.value = floorplans.value[0]?.id ?? null
  // 链接带 ?present=1 时直接进入交互 PPT（给客户发「直接演示」链接用）
  const present = String(route.query.present || '')
  if (!error.value && data.value && (present === '1' || present === 'true')) {
    readerOpen.value = true
  }
})
</script>

<style lang="scss" scoped>
/*
 * 整页纵向滚动
 *
 * 以前是 height:100vh + overflow:hidden 的单屏工具页：左边一列统计、
 * 中间一张图，剩下的地方全是空的。现在内容比一屏长（概览 + 演示 + 整本册子），
 * 让它正常滚动，首屏自然被演示区填满。
 */
.sp {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  /* 跟画布、图纸白底统一：原来 --surface-page = var(--color-palette-ebedf4)，
     和画布白底形成一圈灰框。深色主题由 html.dark 覆盖。 */
  background: var(--surface-page);
}

/* 底部悬浮回执条（ShareReceipt）占位：避免盖住页脚最后一行 */
.sp.has-receipt {
  padding-bottom: 78px;
}

@media print {
  .sp.has-receipt {
    padding-bottom: 0;
  }
}

/* ============ 加载 / 错误 ============ */
.sp-state {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  align-items: center;
  justify-content: center;
  min-height: 60vh;
  padding: 24px;
  color: var(--text-secondary);
  text-align: center;

  h2 {
    margin: 0;
    font-size: 16px;
    font-weight: 600;
    color: var(--text-primary);
  }

  p {
    margin: 0;
    font-size: 13px;
  }
}

.sp-state__hint {
  max-width: 320px;
  line-height: 1.6;
  color: var(--text-placeholder);
}

.sp-spin {
  animation: sp-rotate 1s linear infinite;
}

@keyframes sp-rotate {
  to {
    transform: rotate(360deg);
  }
}

/* ============ 顶栏 ============ */
.sp-head {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  flex-shrink: 0;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  padding: 12px 20px;
  background: var(--surface-card);
  border-bottom: 1px solid var(--border-base);

  h1 {
    margin: 0;
    font-size: 16px;
    font-weight: 600;
    color: var(--text-primary);
  }

  p {
    display: flex;
    flex-wrap: wrap;
    gap: 4px 12px;
    margin: 4px 0 0;
    font-size: 12px;
    color: var(--text-secondary);

    /* 单条信息不拆行：「客户 马超」被拆成「客户」「马超」两行会读不通 */
    > span {
      white-space: nowrap;
    }
  }
}

.sp-head__demo {
  flex-shrink: 0;
  padding: 0 6px;
  font-size: 11px;
  line-height: 17px;
  color: var(--accent-text);
  white-space: nowrap;
  background: var(--state-info-bg);
  border-radius: 9px;
}

.sp-head__confirmed {
  display: inline-flex;
  gap: 2px;
  align-items: center;
  padding: 0 7px;
  font-size: 11px;
  line-height: 17px;
  color: var(--accent-text);
  white-space: nowrap;
  background: var(--state-info-bg);
  border: 1px solid var(--brand-primary);
  border-radius: 9px;
}

.sp-head__actions {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 8px;
}

/* ============ 演示区 ============ */
/*
 * 高度按视口算：顶栏 + 概览条约 132px，其余全给画布。
 *
 * 首屏必须被画布填满 —— 客户打开链接第一眼看到「一张图 + 一大片灰」，
 * 会以为内容没加载完。上限放到 860 是照顾 2K 屏：768 的封顶在
 * 2560×1440 上会让画布显小、上下各空一截。
 */
.sp-stage {
  position: relative;
  flex: none;
  height: clamp(360px, calc(100vh - 132px), 860px);
  display: flex;
  flex-direction: column;
  min-height: 0;
}

/*
 * 底部固定回执条出现时，首屏舞台让出 64px：
 * 否则 1600×1000 首屏里回执条正好压在场景胶囊条（回家模式 / 观影模式…）上。
 */
.sp.has-receipt .sp-stage {
  height: clamp(360px, calc(100vh - 132px - 64px), 860px);
}

.sp-stage__canvas {
  /*
   * 原来是 absolute 占满整个舞台，场景条只能浮在它上面（客户反馈挡住图）。
   * 现在画布和场景条是纵向两段：画布 flex:1 吃掉剩余高度，场景条在下面一条。
   */
  position: relative;
  flex: 1;
  min-height: 0;
}

/* ============ 页脚 ============ */
.sp-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  justify-content: center;
  padding: 20px 16px 28px;
  font-size: 11.5px;
  color: var(--text-placeholder);
  text-align: center;
  border-top: 1px solid var(--border-light);
}

@media (max-width: 860px) {
  /* 窄屏顶栏改成上下两行：标题 + 客户 + 楼层 + 徽章 + 两个按钮一行放不下 */
  .sp-head {
    flex-direction: column;
    gap: 8px;
    align-items: stretch;
    padding: 10px 12px;
  }

  .sp-head__actions {
    justify-content: flex-end;
  }

  /*
   * 手机：画布按宽度定高，场景条落到流内。
   * 场景条留在画布上会盖住户型图下半截 —— 390 宽下 5 个按钮占两行 150px。
   *
   * ★ 必须同时写 `flex: none`：桌面那条 `.sp-stage__canvas { flex: 1 }` 的
   * `flex-basis: 0%` 在纵向 flex 里**优先于 `height`**，只写 height 会被忽略。
   * 实测 390 宽下画布被内容撑到 1175px，户型图按宽度缩放到 390×约 400 后
   * 上下各留一大片空白，客户第一眼以为图没加载完。
   * 高度取 100vw（户型图接近正方形）：图仍按宽度铺满，空白带消失。
   */
  .sp-stage,
  .sp.has-receipt .sp-stage {
    height: auto;
  }

  .sp-stage__canvas {
    position: relative;
    inset: auto;
    flex: none;
    height: 100vw;
  }
}

/* ============ 打印 ============ */
@media print {
  /*
   * 纸面内容二选一：
   *   有册子 → 印册子（ShareDeck 每页 break-after: page）
   *   没册子 → 印 SharePrintSheet（实时清单，它自己在打印时才 display:block）
   *
   * 顶栏、概览带、演示区一律不印：按钮点不了、动画印不出来。
   */
  .sp {
    display: block;
    min-height: 0;
  }

  .sp-head,
  .sp-stage,
  .sp-foot {
    display: none !important;
  }
}
/*
 * 全局解锁（不能用 scoped：选择器要打到 html / body / #app 这些页面外壳，
 * scoped 会给它们加 data-v 属性而匹配不上）。
 */
:global(html.sp-scroll-open),
:global(body.sp-scroll-open) {
  height: auto !important;
  overflow: visible !important;
}

:global(body.sp-scroll-open #app) {
  height: auto !important;
  overflow: visible !important;
}
</style>

<style>
/*
 * 打印纸张（不带 scoped：@page 是全局规则，没有选择器可挂）
 *
 * 16:9 纸张，和屏幕上的册子页面同一个比例。
 *
 * 不用 A4（297×210 = 1.414）：册子是 16:9 排版的，印在 1.414 的纸上
 * 左右必然留白 —— 那正是「PDF 里到处都是空白」的来源。
 * 338×190 = 1.779，与 16:9 的 1.778 差 0.06%，肉眼看不出来。
 *
 * margin: 0 —— 页面内容自己带 40px 内边距，纸张再吃一圈页边距就是双重留白。
 */
@media print {
  @page {
    size: 338mm 190mm;
    margin: 0;
  }

  /*
   * 打印时必须放开外壳的高度与溢出。
   *
   * 管理端的外壳（html / body / #app）在屏幕上是 height:100% + overflow:hidden，
   * 打印时内容比一屏长，外壳不放开就会把第二页以后的内容整段裁掉 ——
   * 实测 22 行设备清单只印出前 13 行，且不报任何错。
   */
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
