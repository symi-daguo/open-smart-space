<script lang="ts" setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Icon } from '@/components/Icon'
import { usePermissionStore } from '@/store/modules/permission'
import { getGlobalSearch, type GlobalSearchItem } from '@/api/saas/search'
import { closeGlobalSearch, openGlobalSearch, useGlobalSearchVisible } from './state'
import { flattenAccessiblePages, matchPageCandidate, type PageCandidate } from './pageRoutes'
import { loadRecentVisits, pushRecentVisit, clearRecentVisits, type RecentVisit } from './recent'
import { isUrl } from '@/utils/is'

interface SearchResult {
  key: string
  kind: 'page' | 'entity'
  title: string
  subtitle?: string
  route: string
  icon?: string
  typeLabel: string
}

const TYPE_LABELS: Record<string, string> = {
  page: '页面',
  entity: '实体',
  customer: '客户',
  project: '项目',
  product: '产品',
  reception: '接待',
  task: '任务'
}

const visible = useGlobalSearchVisible()
const router = useRouter()
const permissionStore = usePermissionStore()

const inputRef = ref<HTMLInputElement>()
const listRef = ref<HTMLElement>()
let lastFocused: HTMLElement | null = null

const keyword = ref('')
const entities = ref<GlobalSearchItem[]>([])
const loading = ref(false)
const error = ref(false)
const activeIndex = ref(0)

/** 最近访问（仅 type/title/route，最多 5 条；localStorage 持久化） */
const recent = ref<RecentVisit[]>([])
const clearBtnRef = ref<HTMLButtonElement>()

let debounceTimer: ReturnType<typeof setTimeout> | null = null
let requestSeq = 0

const pageCandidates = computed<PageCandidate[]>(() =>
  flattenAccessiblePages(permissionStore.getRouters)
)

/** 当前可达菜单页面路径集合：最近访问里的页面条目据此做前端权限复核 */
const accessiblePaths = computed<Set<string>>(
  () => new Set(pageCandidates.value.map((c) => c.path))
)

/** 动态路由里的 404 兜底通配路由，resolve 只命中它视为失效路由 */
const FALLBACK_ROUTE_PATH = '/:pathMatch(.*)*'

const isValidRecentVisit = (item: RecentVisit): boolean => {
  const resolved = router.resolve(item.route)
  if (!resolved.matched.length) return false
  if (resolved.matched.some((r) => r.path === FALLBACK_ROUTE_PATH)) return false
  // 页面条目必须仍在当前可达路由内；实体条目由后端搜索鉴权，前端只校验路由可解析
  if (item.type === 'page') {
    return accessiblePaths.value.has(resolved.path)
  }
  return true
}

const recentItems = computed<RecentVisit[]>(() => recent.value.filter(isValidRecentVisit))

const pageIconFor = (route: string) =>
  pageCandidates.value.find((c) => c.path === route)?.icon

const reloadRecent = () => {
  recent.value = loadRecentVisits()
}

const results = computed<SearchResult[]>(() => {
  const kw = keyword.value.trim()
  // 空关键词：展示最近访问（与搜索结果同一列表，参与同一套键盘圈闭）
  if (!kw) {
    return recentItems.value.map<SearchResult>((item) => ({
      key: `recent:${item.type}:${item.route}`,
      kind: item.type,
      title: item.title,
      route: item.route,
      icon: item.type === 'page' ? pageIconFor(item.route) : undefined,
      typeLabel: TYPE_LABELS[item.type] ?? item.type
    }))
  }
  const pages = pageCandidates.value
    .filter((c) => matchPageCandidate(c, kw))
    .map<SearchResult>((c) => ({
      key: `page:${c.path}`,
      kind: 'page',
      title: c.title,
      route: c.path,
      icon: c.icon,
      typeLabel: TYPE_LABELS.page
    }))
  const entityItems = entities.value.map<SearchResult>((e) => ({
    key: `${e.type}:${e.id}`,
    kind: 'entity',
    title: e.title,
    subtitle: e.subtitle,
    route: e.route,
    icon: e.icon,
    typeLabel: TYPE_LABELS[e.type] ?? e.type
  }))
  return [...pages, ...entityItems]
})

watch(results, () => {
  activeIndex.value = 0
})

const focusInput = () => {
  nextTick(() => inputRef.value?.focus())
}

const loadEntities = async () => {
  const kw = keyword.value.trim()
  if (!kw) {
    entities.value = []
    error.value = false
    loading.value = false
    return
  }
  loading.value = true
  error.value = false
  const seq = ++requestSeq
  try {
    const resp = await getGlobalSearch({ keyword: kw, limit: 8 })
    if (seq !== requestSeq) return
    entities.value = resp.items ?? []
  } catch {
    if (seq !== requestSeq) return
    entities.value = []
    error.value = true
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

const scheduleLoad = () => {
  if (debounceTimer) clearTimeout(debounceTimer)
  debounceTimer = setTimeout(loadEntities, 280)
}

const onKeywordInput = () => {
  activeIndex.value = 0
  scheduleLoad()
}

const close = () => closeGlobalSearch()

const restoreFocus = () => {
  if (lastFocused instanceof HTMLElement && lastFocused.isConnected) {
    lastFocused.focus()
  }
  lastFocused = null
}

watch(visible, (open) => {
  if (open) {
    lastFocused = document.activeElement as HTMLElement | null
    keyword.value = ''
    entities.value = []
    error.value = false
    loading.value = false
    activeIndex.value = 0
    reloadRecent()
    focusInput()
  } else {
    restoreFocus()
  }
})

const parseRoute = (route: string) => {
  const [path, queryStr] = route.split('?')
  const query: Record<string, string> = {}
  queryStr?.split('&').filter(Boolean).forEach((pair) => {
    const [k, v] = pair.split('=')
    if (k) query[k] = decodeURIComponent(v ?? '')
  })
  return { path, query }
}

const choose = (item: SearchResult) => {
  if (!item.route) return
  if (isUrl(item.route)) {
    window.open(item.route)
    close()
    return
  }
  const { path, query } = parseRoute(item.route)
  const resolved = router.resolve({ path, query })
  if (!resolved.matched.length) return
  if (resolved.fullPath === router.currentRoute.value.fullPath) {
    close()
    return
  }
  // 选中页面 / 实体成功后写入最近访问（去重、最新在前、截断 5 条）
  pushRecentVisit({ type: item.kind, title: item.title, route: item.route })
  router.push({ path: resolved.path, query, hash: resolved.hash })
  close()
}

const onClearRecent = () => {
  clearRecentVisits()
  recent.value = []
}

const scrollActiveIntoView = () => {
  nextTick(() => {
    const list = listRef.value
    if (!list) return
    const el = list.children[activeIndex.value] as HTMLElement | undefined
    el?.scrollIntoView({ block: 'nearest' })
  })
}

const moveActive = (delta: number) => {
  const len = results.value.length
  if (!len) return
  activeIndex.value = (activeIndex.value + delta + len) % len
  scrollActiveIntoView()
}

const onInputKeydown = (event: KeyboardEvent) => {
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    moveActive(1)
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    moveActive(-1)
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const item = results.value[activeIndex.value]
    if (item) choose(item)
  } else if (event.key === 'Escape') {
    event.preventDefault()
    close()
  }
}

// 焦点圈闭：Tab 在输入框 / 清除按钮 / 选项之间循环，不把焦点带出弹层
const onPanelKeydown = (event: KeyboardEvent) => {
  if (event.key !== 'Tab') return
  const focusable = [
    inputRef.value,
    clearBtnRef.value,
    ...Array.from(listRef.value?.children ?? [])
  ].filter((el): el is HTMLElement => !!el)
  if (focusable.length === 0) return
  event.preventDefault()
  const current = document.activeElement
  const idx = focusable.indexOf(current as HTMLElement)
  const next = event.shiftKey
    ? focusable[(idx - 1 + focusable.length) % focusable.length]
    : focusable[(idx + 1) % focusable.length]
  next?.focus()
}

const onGlobalKeydown = (event: KeyboardEvent) => {
  if ((event.metaKey || event.ctrlKey) && event.key?.toLowerCase() === 'k') {
    event.preventDefault()
    if (visible.value) close()
    else openGlobalSearch()
    return
  }
  if (event.key === 'Escape' && visible.value) {
    close()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onGlobalKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onGlobalKeydown)
  if (debounceTimer) clearTimeout(debounceTimer)
})

const retry = () => loadEntities()
</script>

<template>
  <Teleport to="body">
    <div
      v-if="visible"
      class="gs-overlay"
      @mousedown.self="close"
    >
      <div
        class="gs-panel"
        role="dialog"
        aria-modal="true"
        aria-label="全局搜索"
        @keydown="onPanelKeydown"
      >
        <div class="gs-input-row">
          <Icon icon="ep:search" class="gs-input-icon" />
          <input
            ref="inputRef"
            v-model="keyword"
            class="gs-input"
            type="text"
            role="combobox"
            aria-expanded="true"
            aria-controls="gs-listbox"
            :aria-activedescendant="activeIndex >= 0 ? `gs-option-${activeIndex}` : ''"
            placeholder="搜索页面、客户、项目、产品…"
            autocomplete="off"
            @input="onKeywordInput"
            @keydown="onInputKeydown"
          />
          <button type="button" class="gs-kbd" aria-label="关闭" @click="close">esc</button>
        </div>

        <div v-if="loading" class="gs-status">搜索中…</div>
        <div v-else-if="error" class="gs-status gs-status--error">
          加载失败
          <button type="button" class="gs-retry" @click="retry">重试</button>
        </div>
        <template v-else>
          <div v-if="!keyword.trim() && recentItems.length" class="gs-recent-head">
            <span class="gs-recent-title">最近访问</span>
            <button
              ref="clearBtnRef"
              type="button"
              class="gs-recent-clear"
              :aria-label="'清除最近访问'"
              @click="onClearRecent"
            >
              清除最近访问
            </button>
          </div>
          <ul v-if="results.length" id="gs-listbox" ref="listRef" class="gs-list" role="listbox">
            <li
              v-for="(item, idx) in results"
              :id="`gs-option-${idx}`"
              :key="item.key"
              class="gs-item"
              :class="{ 'is-active': idx === activeIndex }"
              role="option"
              :aria-selected="idx === activeIndex"
              @mouseenter="activeIndex = idx"
              @click="choose(item)"
            >
              <Icon :icon="item.icon || 'ep:document'" class="gs-item-icon" />
              <div class="gs-item-main">
                <div class="gs-item-title">{{ item.title }}</div>
                <div v-if="item.subtitle" class="gs-item-sub">{{ item.subtitle }}</div>
              </div>
              <span class="gs-item-type">{{ item.typeLabel }}</span>
            </li>
          </ul>
          <div v-else class="gs-status">
            {{ keyword.trim() ? '无匹配结果' : '暂无最近访问' }}
          </div>
        </template>
      </div>
    </div>
  </Teleport>
</template>

<style lang="scss" scoped>
.gs-overlay {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  justify-content: center;
  padding: 12vh 16px 16px;
  background: rgb(31 41 55 / 32%);
  backdrop-filter: blur(2px);
}

.gs-panel {
  width: min(640px, 100%);
  height: fit-content;
  max-height: 68vh;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--symi-surface, var(--color-palette-fffdf9));
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: var(--symi-radius, 14px);
  box-shadow: var(--symi-shadow, 0 8px 24px rgb(31 41 55 / 8%));
}

.gs-input-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
}

.gs-input-icon {
  flex: none;
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-size: 18px;
}

.gs-input {
  flex: 1;
  min-width: 0;
  background: transparent;
  border: none;
  outline: none;
  color: var(--symi-ink, var(--color-palette-1f2937));
  font-size: 15px;

  &::placeholder {
    color: var(--symi-muted, var(--color-palette-6b7280));
  }
}

.gs-kbd {
  flex: none;
  padding: 2px 8px;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: 6px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-size: 12px;
  cursor: pointer;
}

.gs-status {
  padding: 20px 16px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-size: 14px;
  text-align: center;

  &--error {
    color: var(--color-palette-dc2626);
  }
}

.gs-retry {
  margin-left: 8px;
  color: var(--symi-brand, var(--color-palette-2157ac));
  background: none;
  border: none;
  cursor: pointer;
  font-size: 14px;
}

.gs-recent-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 16px 2px;
}

.gs-recent-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--symi-muted, var(--color-palette-6b7280));
}

.gs-recent-clear {
  min-height: 40px;
  padding: 8px 12px;
  border: none;
  border-radius: 8px;
  background: none;
  color: var(--symi-brand, var(--color-palette-2157ac));
  font-size: 12px;
  cursor: pointer;

  &:focus-visible {
    outline: 2px solid color-mix(in srgb, var(--symi-brand, var(--color-palette-2157ac)) 35%, transparent);
    outline-offset: 1px;
  }
}

.gs-list {
  margin: 0;
  padding: 6px;
  overflow-y: auto;
  list-style: none;
}

.gs-item {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 44px;
  padding: 10px 12px;
  border-radius: 10px;
  cursor: pointer;

  &.is-active {
    background: color-mix(in srgb, var(--symi-brand, var(--color-palette-2157ac)) 10%, transparent);
  }
}

.gs-item-icon {
  flex: none;
  width: 18px;
  height: 18px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-size: 18px;
}

.gs-item-main {
  flex: 1;
  min-width: 0;
}

.gs-item-title {
  overflow: hidden;
  color: var(--symi-ink, var(--color-palette-1f2937));
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.gs-item-sub {
  overflow: hidden;
  margin-top: 2px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.gs-item-type {
  flex: none;
  padding: 2px 8px;
  border-radius: 6px;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-size: 12px;
}

@media (max-width: 768px) {
  .gs-overlay {
    align-items: stretch;
    padding: 0;
  }

  .gs-panel {
    width: 100%;
    max-height: 100dvh;
    border-radius: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .gs-panel,
  .gs-item {
    transition: none;
  }
}
</style>
