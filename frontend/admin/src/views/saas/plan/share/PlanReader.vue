<template>
  <!--
    全屏逐页演示（演示模式）

    深色舞台 + 固定 16:9 页框，单页渲染直接复用 DocPagePreview —— 和客户分享页的册子、
    打印出来的 PDF 是同一个组件，不写第二套版式，也就不会出现「演示看到的和拿到手的不一样」。

    交互全部用原生 API：键盘翻页、浏览器全屏、Web Animations API 过渡、
    matchMedia 跟随「减少动态效果」偏好，不引任何动画库。
  -->
  <div
    class="pr"
    role="dialog"
    aria-modal="true"
    :aria-label="`方案全屏演示，第 ${index + 1} 页，共 ${total} 页`"
    @mousemove="wake"
    @touchstart="wake"
  >
    <header class="pr__bar pr__top" :style="chromeStyle">
      <div class="pr__meta">
        <span v-if="planName" class="pr__plan">{{ planName }}</span>
        <span v-if="planName" class="pr__sep">·</span>
        <span class="pr__page-title">{{ currentPage?.label || currentPage?.heading }}</span>
      </div>
      <button
        class="pr__btn"
        type="button"
        :title="fullscreen ? '退出全屏（F）' : '全屏（F）'"
        @click="toggleFullscreen"
      >
        <Icon :icon="fullscreen ? 'mdi:fullscreen-exit' : 'mdi:fullscreen'" :size="16" />
        <span>{{ fullscreen ? '退出全屏' : '全屏' }}</span>
      </button>
    </header>

    <div class="pr__center">
      <div ref="stageRef" class="pr__stage">
        <div class="pr__frame" :style="{ background: theme.bg }">
          <div class="pr__frame-inner">
            <DocPagePreview v-if="currentPage" :page="currentPage" :theme="theme" :index="index" :total="total" />
          </div>
        </div>
      </div>
    </div>

    <footer class="pr__bar pr__bottom" :style="chromeStyle">
      <button class="pr__btn" type="button" :disabled="index === 0" @click="move(-1)">
        <Icon icon="mdi:chevron-left" :size="16" />
        <span>上一页</span>
      </button>
      <div class="pr__dots">
        <button
          v-for="(p, i) in pages"
          :key="i"
          type="button"
          class="pr__dot"
          :class="{ 'is-active': i === index }"
          :style="dotStyle"
          :aria-label="`第 ${i + 1} 页 ${p.label || p.heading || ''}`"
          :aria-current="i === index ? 'true' : undefined"
          @click="jump(i)"
        />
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
      <p class="pr__hint">← → 翻页 · Home / End 首尾 · F 全屏 · Esc 退出</p>
    </footer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import type { DocPageVO, DocThemeVO } from '@/api/saas/plan/doc'
import DocPagePreview from '../doc/DocPagePreview.vue'

defineOptions({ name: 'PlanReader' })

const props = defineProps<{
  pages: DocPageVO[]
  theme: DocThemeVO
  planName?: string
}>()

const emit = defineEmits<{ close: [] }>()

const index = ref(0)
const dir = ref(1)
const fullscreen = ref(false)
const chrome = ref(true)
const reduceMotion = ref(false)

const total = computed(() => props.pages.length)
const currentPage = computed<DocPageVO | undefined>(() => props.pages[index.value])
const pageNo = computed(() => String(index.value + 1).padStart(2, '0'))
const totalNo = computed(() => String(total.value).padStart(2, '0'))

const stageRef = ref<HTMLElement | null>(null)
let anim: Animation | null = null
let hideTimer: number | undefined
let motionMq: MediaQueryList | null = null
let prevOverflow = ''

/** 控制条：静止 2.5s 淡出；减少动效时不做淡入淡出，只瞬时切换 */
const chromeStyle = computed(() => ({
  opacity: chrome.value ? 1 : 0,
  pointerEvents: chrome.value ? 'auto' : 'none',
  transition: reduceMotion.value ? 'none' : 'opacity 220ms ease'
}))
const dotStyle = computed(() => (reduceMotion.value ? { transition: 'none' } : {}))

/** 实时跟随系统「减少动态效果」偏好 */
const syncMotion = () => {
  reduceMotion.value = motionMq?.matches ?? false
}

/** 唤醒控制条，静止 2500ms 后淡出 */
const wake = () => {
  chrome.value = true
  if (hideTimer !== undefined) window.clearTimeout(hideTimer)
  hideTimer = window.setTimeout(() => {
    chrome.value = false
  }, 2500)
}

const go = (next: number, direction: number) => {
  dir.value = direction >= 0 ? 1 : -1
  /*
   * 夹取顺序是 max(0, min(total-1, next))，不能写成 min(total-1, max(0, next))。
   * 后者在 pages 为空（或只剩一张被过滤掉的封面）时 total-1 = -1，
   * 结果 index 落到 -1：页码显示 00 / 00、舞台空白，而且再也回不到 0。
   */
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
    case 'ArrowRight': e.preventDefault(); move(1); break
    case 'ArrowLeft': e.preventDefault(); move(-1); break
    case 'Home': e.preventDefault(); jump(0); break
    case 'End': e.preventDefault(); jump(total.value - 1); break
    case 'Escape':
      e.preventDefault()
      /*
       * 全屏时 Esc 先退全屏，再按一次才退出演示。
       * 浏览器自己也会把 Esc 当作「退出全屏」的快捷键，如果这里无条件 close，
       * 用户按 Esc 想回窗口，结果整场演示被关掉，得重新点开。
       */
      if (document.fullscreenElement) void document.exitFullscreen().catch(() => undefined)
      else emit('close')
      break
    case 'f':
    case 'F': e.preventDefault(); void toggleFullscreen(); break
    default: return
  }
}

/** 翻页过渡：淡入 + 横向位移，快速连按先取消上一段，避免叠加 */
watch(
  [index, dir],
  () => {
    const el = stageRef.value
    if (!el || reduceMotion.value) return
    anim?.cancel()
    anim = el.animate(
      [
        { opacity: 0, transform: `translateX(${dir.value * 24}px)` },
        { opacity: 1, transform: 'translateX(0)' }
      ],
      { duration: 200, easing: 'cubic-bezier(0.22,0.61,0.36,1)' }
    )
  },
  { flush: 'post' }
)

watch(reduceMotion, (v) => {
  if (v) anim?.cancel()
})

onMounted(() => {
  // 打开时锁背景滚动；卸载时若仍在全屏则退出，避免把页面留在全屏态
  prevOverflow = document.body.style.overflow
  document.body.style.overflow = 'hidden'
  motionMq = window.matchMedia('(prefers-reduced-motion: reduce)')
  syncMotion()
  motionMq.addEventListener('change', syncMotion)
  window.addEventListener('keydown', onKey)
  document.addEventListener('fullscreenchange', syncFullscreen)
  wake()
})

onUnmounted(() => {
  document.body.style.overflow = prevOverflow
  motionMq?.removeEventListener('change', syncMotion)
  window.removeEventListener('keydown', onKey)
  document.removeEventListener('fullscreenchange', syncFullscreen)
  if (hideTimer !== undefined) window.clearTimeout(hideTimer)
  anim?.cancel()
  if (document.fullscreenElement) void document.exitFullscreen().catch(() => undefined)
})
</script>

<style scoped>
.pr {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  flex-direction: column;
  background: #14161a;
  color: #fff;
}

.pr__bar {
  display: flex;
  flex-shrink: 0;
  gap: 12px;
  align-items: center;
  padding: 10px 20px;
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
  color: rgb(255 255 255 / 85%);
}

.pr__sep {
  color: rgb(255 255 255 / 40%);
}

.pr__page-title {
  overflow: hidden;
  color: rgb(255 255 255 / 65%);
  text-overflow: ellipsis;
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
  transition: background-color 160ms ease;

  &:hover:not(:disabled) {
    background: rgb(255 255 255 / 16%);
  }

  &:disabled {
    cursor: default;
    opacity: 0.35;
  }
}

.pr__center {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  min-height: 0;
  padding: 8px 20px;
  overflow: hidden;
}

/* 16:9 页面完整可见：宽度取 100%、1280px、按可用高度反推宽度三者最小 */
.pr__stage {
  width: min(100%, 1280px, calc((100vh - 176px) * 16 / 9));
  will-change: transform, opacity;
}

.pr__frame {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  border-radius: 10px;
  box-shadow: 0 24px 64px rgb(0 0 0 / 45%);
}

/* 绝对定位撑满：aspect-ratio 只是首选尺寸，内容比它高时盒子会被撑开 */
.pr__frame-inner {
  position: absolute;
  inset: 0;
}

.pr__dots {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: center;
}

.pr__dot {
  width: 10px;
  height: 10px;
  padding: 0;
  cursor: pointer;
  background: rgb(255 255 255 / 35%);
  border: none;
  border-radius: 50%;
  transition: background 180ms ease, transform 180ms ease;

  &.is-active {
    background: #fff;
    transform: scale(1.25);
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

@media (max-width: 860px) {
  .pr__bar {
    gap: 8px;
    padding: 8px 12px;
  }

  .pr__btn span,
  .pr__plan {
    display: none;
  }
}
</style>
