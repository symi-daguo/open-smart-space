<template>
  <div class="sl">
    <div class="sl__top">
      <el-input
        v-model="keyword"
        size="small"
        placeholder="搜索会话标题"
        clearable
        class="sl__search"
      />
      <el-date-picker
        v-model="dateFilter"
        type="date"
        size="small"
        placeholder="按日期筛选"
        value-format="YYYY-MM-DD"
        clearable
        class="sl__date"
        @change="reload"
      />
    </div>

    <div class="sl__list" v-loading="loading">
      <template v-for="g in groups" :key="g.label">
        <div class="sl__group">{{ g.label }}</div>
        <div
          v-for="s in g.items"
          :key="s.id"
          class="sl__item"
          :class="{ 'is-active': String(s.id) === String(activeId) }"
          @click="pick(s)"
        >
          <div class="sl__item-head">
            <span class="sl__title" :title="s.title || '未命名会话'">
              {{ s.title || '未命名会话' }}
            </span>
            <el-button
              class="sl__del"
              link
              :loading="deletingId === s.id"
              title="删除会话"
              @click.stop="onDelete(s)"
            >
              <Icon icon="ep:delete" :size="12" />
            </el-button>
          </div>
          <div v-if="s.preview" class="sl__preview">{{ s.preview }}</div>
          <div v-if="s.customerId || s.projectId" class="sl__tags">
            <el-tag v-if="s.customerId" size="small" type="info">
              {{ s.customerName || `客户#${s.customerId}` }}
            </el-tag>
            <el-tag v-if="s.projectId" size="small" type="info">
              {{ s.projectName || `项目#${s.projectId}` }}
            </el-tag>
          </div>
          <div class="sl__meta">
            <span>{{ formatCount(s.msgCount) }} 条</span>
            <span>{{ timeText(s.lastTime) }}</span>
          </div>
        </div>
      </template>

      <div v-if="!loading && !list.length" class="sl__empty">
        {{ keyword.trim() ? '没有匹配的会话' : '还没有对话记录' }}
      </div>

      <div v-if="hasMore" class="sl__more">
        <el-button link size="small" :loading="loadingMore" @click="loadMore">加载更多</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 会话列表（独立对话页 / 知识问答页共用）
 *
 * 搜索是**前端过滤**：后端 page 接口只支持 source + date，不支持 keyword。
 * 所以「加载更多」拉到多少条，搜索就能搜到多少条 —— 这一点在数据量大时会显得奇怪，
 * 但总比让用户以为「搜不到就是没有」要好，等后端加了 keyword 再改成服务端搜索。
 */
import dayjs from 'dayjs'
import { ElMessageBox } from 'element-plus'
import {
  deleteChatSession,
  getChatSessionPage,
  type AgentChatSessionVO
} from '@/api/saas/agent/chat'
import { formatCount } from '@/utils/format'
import { formatDate } from '@/utils/formatTime'

const props = withDefaults(
  defineProps<{
    /** 1 = 经营助手 / 2 = 知识问答 */
    source: number
    activeId?: string | number
    /** 外部指定的日期筛选（从日历点进来时带 ?date=） */
    date?: string
  }>(),
  { activeId: undefined, date: undefined }
)

const emit = defineEmits<{
  select: [session: AgentChatSessionVO]
  deleted: [id: string | number]
}>()

const PAGE_SIZE = 20

const keyword = ref('')
const dateFilter = ref<string>(props.date || '')
const list = ref<AgentChatSessionVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const loadingMore = ref(false)
const finished = ref(false)
const deletingId = ref<string | number>()

const hasMore = computed(() => !finished.value && list.value.length < total.value)

/** 今天 / 昨天 / 更早 —— 用格式化后的日期串比较，避免时区与 toLocaleString 差异 */
const groups = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const rows = kw
    ? list.value.filter((s) => (s.title || '').toLowerCase().includes(kw))
    : list.value

  const today = formatDate(new Date(), 'YYYY-MM-DD')
  const yesterday = formatDate(dayjs().subtract(1, 'day').toDate(), 'YYYY-MM-DD')
  const order = ['今天', '昨天', '更早'] as const
  const bucket = new Map<string, AgentChatSessionVO[]>()

  for (const s of rows) {
    const d = s.lastTime ? formatDate(s.lastTime, 'YYYY-MM-DD') : ''
    const label = d === today ? '今天' : d === yesterday ? '昨天' : '更早'
    const arr = bucket.get(label) || []
    arr.push(s)
    bucket.set(label, arr)
  }

  return order.filter((l) => bucket.has(l)).map((l) => ({ label: l, items: bucket.get(l)! }))
})

const timeText = (t?: string) => {
  if (!t) {
    return ''
  }
  const sameDay = formatDate(t, 'YYYY-MM-DD') === formatDate(new Date(), 'YYYY-MM-DD')
  return sameDay ? formatDate(t, 'HH:mm') : formatDate(t, 'MM-DD HH:mm')
}

const fetchPage = async (reset: boolean) => {
  const page = reset ? 1 : pageNo.value
  const res = await getChatSessionPage({
    pageNo: page,
    pageSize: PAGE_SIZE,
    source: props.source,
    date: dateFilter.value || undefined
  })
  const rows = res?.list || []
  total.value = res?.total || 0
  list.value = reset ? rows : list.value.concat(rows)
  pageNo.value = page
  finished.value = rows.length < PAGE_SIZE || list.value.length >= total.value
}

const reload = async () => {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    await fetchPage(true)
  } catch {
    // 接口还没起来时不要弹一堆报错，列表保持空态即可
    list.value = []
    total.value = 0
    finished.value = true
  } finally {
    loading.value = false
  }
}

const loadMore = async () => {
  if (loadingMore.value || !hasMore.value) {
    return
  }
  loadingMore.value = true
  try {
    pageNo.value += 1
    await fetchPage(false)
  } catch {
    pageNo.value = Math.max(1, pageNo.value - 1)
  } finally {
    loadingMore.value = false
  }
}

const pick = (s: AgentChatSessionVO) => emit('select', s)

const onDelete = async (s: AgentChatSessionVO) => {
  try {
    await ElMessageBox.confirm(
      `确认删除会话「${s.title || '未命名会话'}」？删除后不可恢复。`,
      '删除会话',
      { type: 'warning' }
    )
  } catch {
    return
  }
  deletingId.value = s.id
  try {
    await deleteChatSession(s.id)
    list.value = list.value.filter((x) => x.id !== s.id)
    total.value = Math.max(0, total.value - 1)
    emit('deleted', s.id)
  } finally {
    deletingId.value = undefined
  }
}

/** 外部换日期（日历点进来、或页面切月份）时重新拉 */
watch(
  () => props.date,
  (d) => {
    if ((d || '') === dateFilter.value) {
      return
    }
    dateFilter.value = d || ''
    reload()
  }
)

watch(
  () => props.source,
  () => reload()
)

onMounted(reload)

defineExpose({ reload })
</script>

<style lang="scss" scoped>
.sl {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.sl__top {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 8px 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.sl__search,
.sl__date {
  width: 100%;
}

.sl__list {
  flex: 1;
  min-height: 0;
  padding: 4px 6px 12px;
  overflow-y: auto;
}

.sl__group {
  padding: 8px 6px 4px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.sl__item {
  padding: 8px 8px 6px;
  cursor: pointer;
  border: 1px solid transparent;
  border-radius: 8px;
  transition: background 0.12s ease;

  &:hover {
    background: var(--el-fill-color-light);
  }

  &.is-active {
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-7);
  }
}

.sl__item-head {
  display: flex;
  gap: 4px;
  align-items: center;
}

.sl__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--el-text-color-primary);
  white-space: nowrap;
  text-overflow: ellipsis;
}

/* 删除按钮平时不占视觉，悬停才露面 —— 列表项的主作用是「点进去」 */
.sl__del {
  flex: 0 0 auto;
  height: 16px;
  padding: 0 2px;
  opacity: 0;
  transition: opacity 0.12s ease;
}

.sl__item:hover .sl__del {
  opacity: 1;
}

.sl__preview {
  display: -webkit-box;
  margin-top: 2px;
  overflow: hidden;
  -webkit-line-clamp: 2;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
}

.sl__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-top: 4px;
}

.sl__meta {
  display: flex;
  justify-content: space-between;
  margin-top: 4px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.sl__empty {
  padding: 32px 8px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  text-align: center;
}

.sl__more {
  padding-top: 8px;
  text-align: center;
}
</style>
