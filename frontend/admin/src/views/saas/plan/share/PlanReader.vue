<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    交互式 HTML PPT（宽屏响应式 · 16:9 固定画布缩放 · 可嵌入 3D 实景）

    设计参考 reveal.js 的 16:9 scale-to-fit 思路（MIT，未引入其运行时）：
    舞台按 1280×720 固定设计尺寸排版，再整体 transform 缩放到任意窗口/全屏尺寸，
    保证每页版式在任何屏幕上完全一致；键盘/触屏/全屏/进度/讲稿全部原生实现。

    普通页复用 DocPagePreview（与分享页册子、PDF 同一套版式），
    3D 页使用 DeckTwinSlide（真实 Three.js 场景，接入 HA 时展示并控制真实设备，
    未接入时本地虚拟演示）；导出固定 PPT 时抓取当前/首个 3D 页实时画面作为快照。
  -->
  <div
    class="pr"
    role="dialog"
    aria-modal="true"
    :aria-label="`方案交互 PPT，第 ${index + 1} 页，共 ${total} 页`"
    @mousemove="wake"
    @pointerdown="wake"
    @touchstart.passive="onRootTouchStart"
    @touchend.passive="onTouchEnd"
  >
    <header class="pr__bar pr__top" :style="chromeStyle">
      <div class="pr__meta">
        <span v-if="planName" class="pr__plan">{{ planName }}</span>
        <span v-if="planName" class="pr__sep">·</span>
        <span class="pr__badge">交互 PPT</span>
        <span class="pr__page-title">{{ pageTitle }}</span>
      </div>
      <div class="pr__actions">
        <button
          v-if="token"
          class="pr__btn pr__btn--primary"
          type="button"
          :disabled="exporting"
          title="导出固定静态 PPT（含当前 3D 画面快照）"
          @click="downloadPptx"
        >
          <Icon :icon="exporting ? 'mdi:loading' : 'mdi:file-powerpoint-box'" :size="16" :class="{ 'pr__spin': exporting }" />
          <span>{{ exporting ? '正在导出…' : '下载 PPT' }}</span>
        </button>
        <button
          class="pr__btn"
          type="button"
          :title="fullscreen ? '退出全屏（F）' : '全屏（F）'"
          @click="toggleFullscreen"
        >
          <Icon :icon="fullscreen ? 'mdi:fullscreen-exit' : 'mdi:fullscreen'" :size="16" />
          <span>{{ fullscreen ? '退出全屏' : '全屏' }}</span>
        </button>
      </div>
    </header>

    <div ref="centerRef" class="pr__center">
      <div class="pr__viewport" :style="viewportStyle">
        <div ref="frameRef" class="pr__frame" :style="{ background: theme.bg }">
          <div class="pr__frame-inner">
            <DeckTwinSlide
              v-if="currentPage && currentPage.type === 'twin3d'"
              ref="twinSlideRef"
              :key="`twin-${currentPage.floorplanId || index}`"
              :plan-name="planName || ''"
              :plan-key="planKey"
              :floorplan="twinContext(currentPage).floorplan"
              :rooms="twinContext(currentPage).rooms"
              :items="twinContext(currentPage).items"
              :walls="twinContext(currentPage).walls"
              :floors="twinContext(currentPage).floors"
              :token="token"
              :allow-device="allowDevice"
              :mode="mode"
              :scenes="scenes"
              :entity-item-map="entityItemMap"
              @open-full="openFullTwin"
              @device-change="(p) => emit('device-change', p)"
            />
            <DocPagePreview
              v-else-if="currentPage"
              :page="currentPage"
              :theme="theme"
              :index="normalIndex(currentPage)"
              :total="normalTotal"
            />
          </div>
        </div>
      </div>
      <div v-if="exporting" class="pr__exporting">
        <Icon icon="mdi:loading" :size="18" class="pr__spin" />
        <span>正在抓取 3D 画面并生成固定 PPT…</span>
      </div>
    </div>

    <footer class="pr__bar pr__bottom" :style="chromeStyle">
      <button class="pr__btn" type="button" :disabled="index === 0" @click="move(-1)">
        <Icon icon="mdi:chevron-left" :size="16" />
        <span>上一页</span>
      </button>
      <div class="pr__dots">
        <button
          v-for="(p, i) in pagesAll"
          :key="i"
          type="button"
          class="pr__dot"
          :class="{ 'is-active': i === index, 'is-twin': p.type === 'twin3d' }"
          :style="dotStyle"
          :aria-label="`第 ${i + 1} 页 ${p.label || p.heading || ''}`"
          :aria-current="i === index ? 'true' : undefined"
          @click="jump(i)"
        ></button>
      </div>
      <button class="pr__btn" type="button" :disabled="index >= total - 1" @click="move(1)">
        <span>下一页</span>
        <Icon icon="mdi:chevron-right" :size="16" />
      </button>
      <span class="pr__folio">{{ pageNo }} / {{ totalNo }}</span>
      <button class="pr__btn pr__btn--close" type="button" @click="emit('close')">
        <Icon icon="mdi:close" :size="16" />
        <span>关闭</span>
      </button>
      <p class="pr__hint">← → 翻页 · Home / End 首尾 · F 全屏 · Esc 退出 · 3D 页可点击设备交互</p>
    </footer>

    <div v-if="toast" class="pr__toast">{{ toast }}</div>
    <div class="pr__rotate-tip">
      <Icon icon="mdi:phone-rotate-landscape" :size="16" />
      <span>横屏观看效果更佳</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { Icon } from '@iconify/vue'
import type { DocPageVO, DocThemeVO } from '@/api/saas/plan/doc'
import { exportSharedPptx } from '@/api/saas/plan/share'
import DocPagePreview from '../doc/DocPagePreview.vue'
import DeckTwinSlide from './DeckTwinSlide.vue'

defineOptions({ name: 'PlanReader' })

interface ReaderPage extends DocPageVO {
  /** 3D 页附加字段：所属户型图 */
  floorplanId?: string
  floorName?: string
}

const props = withDefaults(
  defineProps<{
    pages: DocPageVO[]
    theme: DocThemeVO
    planName?: string
    /** 分享数据（用于生成 3D 实景页与楼层信息） */
    plan?: any
    scenes?: any[]
    entityItemMap?: Record<string, any>
    token?: string
    allowDevice?: boolean
    mode?: number
    /** 从分享页自动打开（?present=1） */
    autoOpen?: boolean
  }>(),
  {
    planName: '',
    plan: null,
    scenes: () => [],
    entityItemMap: () => ({}),
    token: '',
    allowDevice: false,
    mode: 1,
    autoOpen: false
  }
)

const emit = defineEmits<{
  close: []
  'device-change': [payload: { itemId: string; visual: any }]
  'page-change': [pageNo: number]
}>()

const index = ref(0)
const dir = ref(1)
const fullscreen = ref(false)
const chrome = ref(true)
const reduceMotion = ref(false)
const scale = ref(1)
const exporting = ref(false)
const toast = ref('')

const centerRef = ref<HTMLElement | null>(null)
const frameRef = ref<HTMLElement | null>(null)
const twinSlideRef = ref<any>(null)

const DESIGN_W = 1280
const DESIGN_H = 720
const floorplans = computed<any[]>(() => props.plan?.floorplans || [])
const planKey = computed(() => String(props.plan?.planId || props.plan?.planNo || props.planName || 'share'))

/** 无交付册时的兜底封面页：保证客户仍可用交互 PPT 查看 3D 实景 */
const fallbackCover = computed<ReaderPage>(() => {
  const roomCount = floorplans.value.reduce((sum, f) => sum + (f.rooms?.length || 0), 0)
  const itemCount = floorplans.value.reduce((sum, f) => sum + (f.items?.length || 0), 0)
  return {
    type: 'cover',
    label: '封面',
    heading: props.planName || '智能空间方案',
    subtitle: `${floorplans.value.length || 1} 层 · ${roomCount} 个空间 · ${itemCount} 个点位`,
    body: props.plan?.customerName ? `客户 ${props.plan.customerName}` : '',
    enabled: true
  }
})

/** 动态页序：交付册页 + 每个楼层一页 3D 实景交互（紧跟户型总览页） */
const pagesAll = computed<ReaderPage[]>(() => {
  const src = (props.pages || []).filter((p) => p.enabled !== false)
  let base: ReaderPage[] = src.map((p) => ({ ...p }))
  if (!base.length) base = [fallbackCover.value]
  const twinPages: ReaderPage[] = floorplans.value
    .filter((fp) => fp && (fp.id != null || fp.name))
    .map((fp, idx) => ({
      type: 'twin3d',
      label: `3D 实景 · ${fp.name || `楼层 ${idx + 1}`}`,
      heading: '3D 实景交互',
      subtitle: '点击设备查看状态与动作，可切换视角与场景预览',
      enabled: true,
      floorplanId: String(fp.id),
      floorName: fp.name || `楼层 ${idx + 1}`
    }))
  if (!twinPages.length) return base
  let insertAt = base.findIndex((p) => p.type === 'floorplan')
  if (insertAt >= 0) {
    insertAt += 1
  } else {
    const ov = base.findIndex((p) => p.type === 'overview')
    insertAt = ov >= 0 ? ov + 1 : Math.min(1, base.length)
  }
  return [...base.slice(0, insertAt), ...twinPages, ...base.slice(insertAt)]
})

const total = computed(() => pagesAll.value.length)
const currentPage = computed<ReaderPage | undefined>(() => pagesAll.value[index.value])
const pageNo = computed(() => String(index.value + 1).padStart(2, '0'))
const totalNo = computed(() => String(total.value).padStart(2, '0'))
const pageTitle = computed(() => currentPage.value?.label || currentPage.value?.heading || '')
const normalTotal = computed(() => pagesAll.value.filter((p) => p.type !== 'twin3d').length)
const normalIndex = (page: ReaderPage) => {
  const idx = pagesAll.value.findIndex((p) => p === page)
  return pagesAll.value.slice(0, Math.max(0, idx)).filter((p) => p.type !== 'twin3d').length
}

const viewportStyle = computed(() => ({
  transform: `translate(-50%, -50%) scale(${scale.value})`
}))

const twinContext = (page: ReaderPage) => {
  const fp = floorplans.value.find((f) => String(f.id) === String(page.floorplanId)) || null
  const walls = (props.plan?.walls || []).filter((w: any) => String(w.floorplanId) === String(fp?.id))
  return {
    floorplan: fp,
    rooms: fp?.rooms || [],
    items: fp?.items || [],
    walls,
    floors: floorplans.value.map((f) => ({
      id: f.id,
      name: f.name || '楼层',
      floorIndex: f.floorIndex
    }))
  }
}

const openFullTwin = () => {
  if (!props.token) return
  const base = String(import.meta.env.VITE_BASE_PATH || '/').replace(/\/$/, '')
  const id = props.plan?.planId
  const qs = new URLSearchParams()
  if (id != null) qs.set('id', String(id))
  qs.set('token', props.token)
  qs.set('view', 'twin')
  window.open(`${base}/plan/viewer?${qs.toString()}`, '_blank', 'noopener')
}

let toastTimer: number | undefined
const notify = (msg: string) => {
  toast.value = msg
  if (toastTimer !== undefined) window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => {
    toast.value = ''
  }, 2800)
}

/**
 * 控制条：静止 2.5s 淡出；减少动效时不做淡入淡出，只瞬时切换。
 *
 * 指针事件始终保持 auto：淡出只是视觉透明，不阻断按钮点击。否则静止后第一次
 * 点「下载 PPT / 关闭 / 翻页」会被 pointer-events:none 吞掉，必须先晃一下鼠标才生效。
 * 顶/底条与中间舞台是兄弟节点，互不重叠，不会挡到 3D 舞台交互。
 */
const chromeStyle = computed(() => ({
  opacity: chrome.value ? 1 : 0,
  pointerEvents: 'auto' as const,
  transition: reduceMotion.value ? 'none' : 'opacity 220ms ease'
}))
const dotStyle = computed(() => (reduceMotion.value ? { transition: 'none' } : {}))

let anim: Animation | null = null
let hideTimer: number | undefined
let motionMq: MediaQueryList | null = null
let resizeObs: ResizeObserver | null = null
let prevOverflow = ''

const syncMotion = () => {
  reduceMotion.value = motionMq?.matches ?? false
}

const wake = () => {
  chrome.value = true
  if (hideTimer !== undefined) window.clearTimeout(hideTimer)
  hideTimer = window.setTimeout(() => {
    chrome.value = false
  }, 2500)
}

const updateScale = () => {
  const el = centerRef.value
  if (!el) return
  const w = el.clientWidth - 24
  const h = el.clientHeight - 16
  if (w <= 0 || h <= 0) return
  scale.value = Math.max(0.1, Math.min(w / DESIGN_W, h / DESIGN_H))
}

const go = (next: number, direction: number) => {
  dir.value = direction >= 0 ? 1 : -1
  index.value = Math.max(0, Math.min(total.value - 1, next))
  wake()
}
const move = (delta: number) => go(index.value + delta, delta)
const jump = (i: number) => go(i, i >= index.value ? 1 : -1)

const toggleFullscreen = async () => {
  try {
    if (document.fullscreenElement) await document.exitFullscreen()
    else await document.documentElement.requestFullscreen()
  } catch {
    // 浏览器可能因缺少用户手势拒绝全屏；页内浮层本身已是全视口，直接忽略
  }
}
const syncFullscreen = () => {
  fullscreen.value = Boolean(document.fullscreenElement)
}

/** 键盘操作：焦点在输入框内或带修饰键时不拦截 */
const onKey = (e: KeyboardEvent) => {
  if (e.defaultPrevented || e.metaKey || e.ctrlKey || e.altKey) return
  const el = e.target as HTMLElement | null
  if (el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.isContentEditable)) return
  wake()
  switch (e.key) {
    case 'ArrowRight':
    case 'PageDown':
      e.preventDefault()
      move(1)
      break
    case 'ArrowLeft':
    case 'PageUp':
      e.preventDefault()
      move(-1)
      break
    case 'Home':
      e.preventDefault()
      jump(0)
      break
    case 'End':
      e.preventDefault()
      jump(total.value - 1)
      break
    case 'Escape':
      e.preventDefault()
      if (document.fullscreenElement) void document.exitFullscreen().catch(() => undefined)
      else emit('close')
      break
    case 'f':
    case 'F':
      e.preventDefault()
      void toggleFullscreen()
      break
    default:
      return
  }
}

/** 触屏左右滑动翻页（滑动距离 > 48px 且非控件区域） */
let touchStartX = 0
let touchStartY = 0
const onRootTouchStart = (e: TouchEvent) => {
  wake()
  const t = e.touches?.[0]
  if (!t) return
  touchStartX = t.clientX
  touchStartY = t.clientY
}
const onTouchEnd = (e: TouchEvent) => {
  const t = e.changedTouches?.[0]
  if (!t) return
  const dx = t.clientX - touchStartX
  const dy = t.clientY - touchStartY
  if (Math.abs(dx) < 56 || Math.abs(dx) < Math.abs(dy) * 1.4) return
  const el = e.target as HTMLElement | null
  if (el?.closest('.dts__panel, .dts__bottom, .dts__top, button, input')) return
  move(dx < 0 ? 1 : -1)
}

/** 翻页过渡：只动内层 frame，避免覆盖 viewport 的缩放 transform */
watch(
  [index, dir],
  () => {
    const el = frameRef.value
    if (!el || reduceMotion.value) return
    anim?.cancel()
    anim = el.animate(
      [
        { opacity: 0, transform: `translateX(${dir.value * 22}px)` },
        { opacity: 1, transform: 'translateX(0)' }
      ],
      { duration: 200, easing: 'cubic-bezier(0.22,0.61,0.36,1)' }
    )
  },
  { flush: 'post' }
)

/** 翻页钩子：对外上报当前页码（从 1 开始），公开页据此上报 page 活动 */
watch(
  index,
  (v) => {
    emit('page-change', v + 1)
  },
  { flush: 'post' }
)

watch(reduceMotion, (v) => {
  if (v) anim?.cancel()
})

const wait = (ms: number) => new Promise<void>((res) => window.setTimeout(res, ms))

/** 等待 3D 页场景初始化完成（最多 6 秒） */
const waitTwinReady = async (timeoutMs = 6000) => {
  const start = Date.now()
  while (Date.now() - start < timeoutMs) {
    if (twinSlideRef.value?.isReady?.()) return true
    await wait(160)
  }
  return Boolean(twinSlideRef.value?.isReady?.())
}

/**
 * 抓取实时 3D 画面快照
 *
 * 当前就在 3D 页直接抓；否则临时跳到第一个 3D 页渲染后抓取，再恢复原页。
 * 场景初始化失败/超时返回 null，由导出流程回退到后端渲染图（不阻塞下载）。
 */
const collectTwinSnapshot = async (): Promise<string | null> => {
  const hasTwin = pagesAll.value.some((p) => p.type === 'twin3d')
  if (!hasTwin) return null
  if (currentPage.value?.type === 'twin3d') {
    await waitTwinReady()
    await wait(320)
    return twinSlideRef.value?.captureSnapshot?.() || null
  }
  const prev = index.value
  const target = pagesAll.value.findIndex((p) => p.type === 'twin3d')
  if (target < 0) return null
  index.value = target
  await nextTick()
  try {
    const ok = await waitTwinReady()
    if (!ok) return null
    await wait(420)
    return twinSlideRef.value?.captureSnapshot?.() || null
  } finally {
    index.value = prev
  }
}

const saveBlob = (blob: Blob, fileName: string) => {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName || '方案演示册.pptx'
  document.body.appendChild(a)
  a.click()
  a.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 4000)
}

/**
 * 导出固定静态 PPT（含 3D 实景快照）
 * @returns 是否成功（分享页顶栏按钮据此决定是否关闭浮层）
 */
const downloadPptx = async (): Promise<boolean> => {
  if (!props.token) {
    notify('当前页面不支持导出 PPT')
    return false
  }
  if (exporting.value) return false
  exporting.value = true
  try {
    const snapshot = await collectTwinSnapshot()
    let result: { blob: Blob; fileName: string }
    try {
      result = await exportSharedPptx(props.token, snapshot)
    } catch (err: any) {
      // 快照被后端拒绝（400）时自动回退为无快照导出，保证客户仍能拿到 PPT
      if (snapshot && /快照|400/.test(String(err?.message || ''))) {
        result = await exportSharedPptx(props.token, null)
      } else {
        throw err
      }
    }
    saveBlob(result.blob, result.fileName)
    notify(snapshot ? '已导出固定 PPT（含 3D 实景快照）' : '已导出固定 PPT')
    return true
  } catch (err: any) {
    notify(err?.message || '导出失败，请稍后重试')
    return false
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  prevOverflow = document.body.style.overflow
  document.body.style.overflow = 'hidden'
  motionMq = window.matchMedia('(prefers-reduced-motion: reduce)')
  syncMotion()
  motionMq.addEventListener('change', syncMotion)
  window.addEventListener('keydown', onKey)
  document.addEventListener('fullscreenchange', syncFullscreen)
  if (typeof ResizeObserver !== 'undefined' && centerRef.value) {
    resizeObs = new ResizeObserver(updateScale)
    resizeObs.observe(centerRef.value)
  }
  window.addEventListener('resize', updateScale)
  updateScale()
  wake()
})

onUnmounted(() => {
  document.body.style.overflow = prevOverflow
  motionMq?.removeEventListener('change', syncMotion)
  window.removeEventListener('keydown', onKey)
  window.removeEventListener('resize', updateScale)
  resizeObs?.disconnect()
  document.removeEventListener('fullscreenchange', syncFullscreen)
  if (hideTimer !== undefined) window.clearTimeout(hideTimer)
  if (toastTimer !== undefined) window.clearTimeout(toastTimer)
  anim?.cancel()
  if (document.fullscreenElement) void document.exitFullscreen().catch(() => undefined)
})

defineExpose({ downloadPptx, collectTwinSnapshot })
</script>

<style scoped>
.pr {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  flex-direction: column;
  background: var(--color-palette-14161a);
  color: var(--color-palette-ffffff);
  touch-action: pan-y;
}

.pr__bar {
  display: flex;
  flex-shrink: 0;
  gap: 12px;
  align-items: center;
  padding: 10px 20px;
  min-width: 0;
}

.pr__top {
  justify-content: space-between;
}

.pr__bottom {
  flex-wrap: wrap;
  justify-content: center;
  padding-bottom: 14px;
}

.pr__meta {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pr__plan {
  font-weight: 600;
  color: rgb(255 255 255 / 88%);
  overflow: hidden;
  text-overflow: ellipsis;
}

.pr__sep {
  color: rgb(255 255 255 / 40%);
}

.pr__badge {
  flex: none;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 600;
  color: var(--color-palette-dbeafe);
  background: rgb(22 119 255 / 28%);
  border: 1px solid rgb(147 197 253 / 35%);
}

.pr__page-title {
  overflow: hidden;
  color: rgb(255 255 255 / 65%);
  text-overflow: ellipsis;
}

.pr__actions {
  display: flex;
  flex: none;
  gap: 8px;
  align-items: center;
}

.pr__btn {
  display: inline-flex;
  flex-shrink: 0;
  gap: 5px;
  align-items: center;
  padding: 6px 12px;
  font-size: 12.5px;
  color: rgb(255 255 255 / 85%);
  cursor: pointer;
  background: rgb(255 255 255 / 8%);
  border: 1px solid rgb(255 255 255 / 14%);
  border-radius: 8px;
  transition: background-color 160ms ease, border-color 160ms ease;

  &:hover:not(:disabled) {
    background: rgb(255 255 255 / 16%);
  }

  &:disabled {
    cursor: default;
    opacity: 0.45;
  }
}

.pr__btn--primary {
  color: var(--color-palette-ffffff);
  background: var(--color-palette-1677ff);
  border-color: var(--color-palette-1677ff);

  &:hover:not(:disabled) {
    background: var(--color-palette-0e63e0);
  }
}

.pr__btn--close {
  margin-left: 4px;
}

.pr__spin {
  animation: pr-spin 0.9s linear infinite;
}
@keyframes pr-spin {
  to {
    transform: rotate(360deg);
  }
}

.pr__center {
  position: relative;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

/* 固定 1280×720 设计画布：通过 transform 缩放，任何屏幕版式一致（参考 reveal.js scale-to-fit） */
.pr__viewport {
  position: absolute;
  top: 50%;
  left: 50%;
  width: 1280px;
  height: 720px;
  transform-origin: center center;
  will-change: transform;
}

.pr__frame {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  border-radius: 10px;
  box-shadow: 0 24px 64px rgb(0 0 0 / 45%);
  will-change: transform, opacity;
}

.pr__frame-inner {
  position: absolute;
  inset: 0;
}

.pr__exporting {
  position: absolute;
  top: 14px;
  left: 50%;
  z-index: 4;
  display: inline-flex;
  gap: 8px;
  align-items: center;
  padding: 7px 14px;
  font-size: 12px;
  color: var(--color-palette-ffffff);
  pointer-events: none;
  background: rgb(15 23 42 / 88%);
  border: 1px solid rgb(255 255 255 / 16%);
  border-radius: 999px;
  box-shadow: 0 10px 28px rgb(0 0 0 / 35%);
  transform: translateX(-50%);
}

.pr__dots {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  align-items: center;
  justify-content: center;
}

.pr__dot {
  width: 9px;
  height: 9px;
  padding: 0;
  cursor: pointer;
  background: rgb(255 255 255 / 32%);
  border: none;
  border-radius: 50%;
  transition: background 180ms ease, transform 180ms ease;

  &.is-twin {
    border-radius: 3px;
    background: rgb(96 165 250 / 65%);
  }

  &.is-active {
    background: var(--color-palette-ffffff);
    transform: scale(1.25);
  }

  &.is-active.is-twin {
    background: var(--color-palette-7dd3fc);
  }
}

.pr__folio {
  font-size: 12.5px;
  font-variant-numeric: tabular-nums;
  color: rgb(255 255 255 / 65%);
}

.pr__hint {
  width: 100%;
  margin: 2px 0 0;
  font-size: 11.5px;
  color: rgb(255 255 255 / 45%);
  text-align: center;
}

.pr__toast {
  position: absolute;
  bottom: 108px;
  left: 50%;
  z-index: 10;
  padding: 9px 18px;
  font-size: 12.5px;
  color: var(--color-palette-ffffff);
  white-space: nowrap;
  background: rgb(15 23 42 / 92%);
  border: 1px solid rgb(255 255 255 / 16%);
  border-radius: 999px;
  box-shadow: 0 12px 30px rgb(0 0 0 / 35%);
  transform: translateX(-50%);
}

.pr__rotate-tip {
  display: none;
  position: absolute;
  top: 54px;
  left: 50%;
  z-index: 8;
  gap: 6px;
  align-items: center;
  padding: 5px 12px;
  font-size: 11px;
  color: var(--color-palette-fde68a);
  background: rgb(15 23 42 / 82%);
  border: 1px solid rgb(253 230 138 / 28%);
  border-radius: 999px;
  transform: translateX(-50%);
}

@media (orientation: portrait) and (max-width: 760px) {
  .pr__rotate-tip {
    display: inline-flex;
  }
}

@media (max-width: 860px) {
  .pr__bar {
    gap: 8px;
    padding: 8px 12px;
  }

  .pr__btn span,
  .pr__plan,
  .pr__page-title,
  .pr__hint {
    display: none;
  }

  .pr__btn--primary span {
    display: none;
  }

  .pr__actions {
    gap: 6px;
  }

  .pr__toast {
    bottom: 96px;
    max-width: 86%;
    font-size: 11.5px;
    white-space: normal;
    text-align: center;
  }
}
</style>