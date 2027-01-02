<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="cal">
    <!-- 头部：月份切换。日历的默认视图永远是「本月」，所以「今天」按钮只在离开本月时出现 -->
    <div class="cal__head">
      <div class="cal__title">
        <Icon icon="ep:calendar" :size="15" />
        <span>{{ data.year }} 年 {{ data.month }} 月</span>
        <span class="cal__total">{{ data.total }} 项</span>
      </div>
      <div class="cal__nav">
        <el-button link size="small" @click="toggleCalendar" :title="calendarCollapsed ? '展开日历' : '折叠日历'">
          <Icon :icon="calendarCollapsed ? 'ep:arrow-down' : 'ep:arrow-up'" />
        </el-button>
        <el-button link size="small" @click="shift(-1)">
          <Icon icon="ep:arrow-left" />
        </el-button>
        <el-button v-if="!isCurrentMonth" link size="small" @click="backToToday">今天</el-button>
        <el-button link size="small" @click="shift(1)">
          <Icon icon="ep:arrow-right" />
        </el-button>
      </div>
    </div>

    <div v-show="!calendarCollapsed" class="cal__body" v-loading="loading">
      <div class="cal__main">
      <!-- 左：月历网格 -->
      <div class="cal__grid">
        <div v-for="w in WEEK_LABELS" :key="w" class="cal__week">{{ w }}</div>
        <div
          v-for="cell in cells"
          :key="cell.key"
          class="cal__cell"
          :class="{
            'is-out': !cell.inMonth,
            'is-today': cell.date === data.today,
            'is-active': cell.date === selectedDate,
            'has-event': cell.count > 0
          }"
          @click="pickDay(cell)"
        >
          <span class="cal__num">{{ cell.day }}</span>
          <div class="cal__marks">
            <!--
              当天事项数用数字直说，不用「3 个圆点 + 56」这种缩略表达：
              用户看到「+56」第一反应是「这是什么」，而「●59」一眼就是「这天 59 件事」。
            -->
            <span v-if="cell.count > 0" class="cal__count" :title="`当天 ${cell.count} 项安排`">
              <i></i>{{ cell.count > 99 ? '99+' : cell.count }}
            </span>
            <!-- 对话条数单独一个标记：和业务事件是两类东西，混在一个数字里会看不懂 -->
            <span
              v-if="cell.chatCount > 0"
              class="cal__chat"
              :title="`当天提问 ${cell.chatCount} 次`"
            >
              <Icon icon="ep:chat-dot-round" :size="9" />{{
                cell.chatCount > 99 ? '99+' : cell.chatCount
              }}
            </span>
          </div>
        </div>
      </div>

      <!-- 右：选中日的事件清单 -->
      <div class="cal__list">
        <div class="cal__list-head">
          <span>{{ selectedDateLabel }}</span>
          <span class="cal__list-count">{{ selectedSummary }}</span>
        </div>
        <div v-if="!selectedDay && !chatRows.length" class="cal__empty">
          <Icon icon="ep:coffee" :size="22" />
          <p>这天没有排期</p>
        </div>
        <div v-else class="cal__items">
          <div
            v-for="(it, idx) in selectedDay?.items || []"
            :key="idx"
            class="cal__item"
            :class="{ 'is-clickable': !!jumpTarget(it.kind) }"
            :title="jumpTarget(it.kind) ? `打开对应的${jumpTarget(it.kind)!.label}` : ''"
            @click="goBiz(it)"
          >
            <span class="cal__item-icon" :class="`is-${kindMeta(it.kind).tone}`">
              <Icon :icon="kindMeta(it.kind).icon" :size="14" />
            </span>
            <div class="cal__item-main">
              <div class="cal__item-title">{{ it.title }}</div>
              <div class="cal__item-sub">
                {{ kindMeta(it.kind).label }}
                <template v-if="it.time"> · {{ it.time }}</template>
              </div>
            </div>
            <Icon v-if="jumpTarget(it.kind)" icon="ep:arrow-right" :size="12" class="cal__item-go" />
          </div>

          <!--
            对话记录是**追加**在业务事件后面的第二组：它和「项目开工」「客户预约」不是一类事，
            混在同一个列表里会被当成日程。分成单独一组，一眼能分清「今天有安排」和「今天问过什么」。
          -->
          <template v-if="chatRows.length">
            <div class="cal__group"> 对话记录 · 当天提问 {{ chatDayCount }} 次 </div>
            <div
              v-for="row in chatRows"
              :key="row.key"
              class="cal__item is-clickable"
              :title="`打开${row.label}的历史对话`"
              @click="goChat(row)"
            >
              <span class="cal__item-icon is-info">
                <Icon :icon="row.icon" :size="14" />
              </span>
              <div class="cal__item-main">
                <div class="cal__item-title">{{ row.label }}</div>
                <div class="cal__item-sub">{{ row.count }} {{ row.unit }}</div>
              </div>
              <Icon icon="ep:arrow-right" :size="12" class="cal__item-go" />
            </div>
          </template>
        </div>
      </div>
      </div>

      <!--
        经营助手：空闲时可折叠，折叠状态本地记忆。
        展开后保留原有会话恢复 / 发送 / 确认动作，不改聊天逻辑。
      -->
      <div class="cal__agent">
        <button type="button" class="cal__agent-head" @click="toggleAgent">
          <Icon icon="ep:chat-dot-round" :size="13" />
          <span>经营助手</span>
          <Icon :icon="agentCollapsed ? 'ep:arrow-down' : 'ep:arrow-up'" :size="12" class="cal__agent-chevron" />
        </button>
        <div v-show="!agentCollapsed" class="cal__agent-body">
          <AgentPanel />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 工作台日历卡片
 *
 * 数据来自 `/saas/stats/workbench/calendar`：把「有日期语义」的业务事件聚合成一条时间线
 * （项目开工/计划完工、施工任务起止、派工计划、客户预约、客户待跟进）。
 *
 * 两条取舍：
 *   1. **只标「有事的天」**，其余天不画点 —— 一眼就知道哪几天要跑现场，比满屏灰点有用。
 *   2. **点日期才展开清单**，不把一个月的事件平铺出来 —— 平铺出来是一堆长列表，看不出节奏。
 *
 * 图标用 Element Plus 图标集（项目已全局注册），不用 iconify：
 *   日历的事件类型不在点位图标那 135 个离线子集里，用 mdi 会去 CDN 拉、内网变空白。
 */
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import AgentPanel from './AgentPanel.vue'
import {
  getWorkbenchCalendar,
  type CalendarDayVO,
  type CalendarEventKind,
  type WorkbenchCalendarVO
} from '@/api/saas/stats'
import {
  CHAT_SOURCE,
  getChatCalendar,
  getChatSessionPage,
  type ChatCalendarItemVO
} from '@/api/saas/agent/chat'
import { formatDate } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'WorkbenchCalendar' })

/** 日历上的对话角标依赖 saas:agent:chat:query；无权限时保持纯业务日历，不发 403 请求 */
const canViewChatHistory = checkPermi(['saas:agent:chat:query'])

const router = useRouter()

const WEEK_LABELS = ['一', '二', '三', '四', '五', '六', '日']

/** 事件类型 → 中文 + 图标 + 色调。色调只区分「要动手 / 要见人」，不做花哨分类 */
const KIND_META: Record<CalendarEventKind, { label: string; icon: string; tone: string }> = {
  project_start: { label: '项目开工', icon: 'ep:video-play', tone: 'primary' },
  project_end: { label: '计划完工', icon: 'ep:flag', tone: 'warning' },
  task_start: { label: '施工任务', icon: 'ep:tools', tone: 'primary' },
  task_end: { label: '任务截止', icon: 'ep:alarm-clock', tone: 'warning' },
  dispatch_start: { label: '派工计划', icon: 'ep:user', tone: 'info' },
  appointment: { label: '客户预约', icon: 'ep:phone', tone: 'success' },
  follow: { label: '客户跟进', icon: 'ep:bell', tone: 'success' }
}
const kindMeta = (kind: string) => KIND_META[kind as CalendarEventKind] || KIND_META.task_start

/**
 * 事件类型 → 跳哪儿
 *
 * 只跳「确实存在的页面」（都在 system_menu 里核过）：
 *   项目列表 /project/list、派工单 /project/dispatch、客户列表 /customer/customer
 * 项目与客户列表页目前**不支持** query 过滤，所以只能跳到列表；
 * 派工单页支持 ?projectId=，就把项目 id 带上（bizId 对派工来说就是 project_id）。
 * 不做假跳转：没有目标页的类型（目前没有）就不给点击态。
 */
const JUMP_MAP: Partial<
  Record<CalendarEventKind, { path: string; label: string; idParam?: string }>
> = {
  // 项目类事件（含施工任务，bizId 都是 project_id）→ 项目列表并直接打开那条
  project_start: { path: '/project/list', label: '项目', idParam: 'id' },
  project_end: { path: '/project/list', label: '项目', idParam: 'id' },
  task_start: { path: '/project/list', label: '项目', idParam: 'id' },
  task_end: { path: '/project/list', label: '项目', idParam: 'id' },
  // 派工单页的入口参数叫 projectId（它按项目筛派工单）
  dispatch_start: { path: '/project/dispatch', label: '派工单', idParam: 'projectId' },
  appointment: { path: '/customer/customer', label: '客户', idParam: 'id' },
  follow: { path: '/customer/customer', label: '客户', idParam: 'id' }
}

const jumpTarget = (kind: string) => JUMP_MAP[kind as CalendarEventKind]

/**
 * 跳到对应业务并直接打开那条记录
 *
 * 两个列表页都已支持 `?id=`（打开该记录的编辑弹窗），所以这里必须把 bizId 带上 ——
 * 只跳列表让人自己找，等于没做「点一下就看到」。
 */
const goBiz = (it: { kind: string; bizId?: string }) => {
  const target = jumpTarget(it.kind)
  if (!target) {
    return
  }
  router.push({
    path: target.path,
    query: target.idParam && it.bizId ? { [target.idParam]: it.bizId } : undefined
  })
}

const loading = ref(false)

/** 日历 / 助手折叠状态，本地记忆；默认展开 */
const calendarCollapsed = ref(localStorage.getItem('wb.calendar.collapsed') === '1')
const agentCollapsed = ref(localStorage.getItem('wb.agent.collapsed') === '1')

const toggleCalendar = () => {
  calendarCollapsed.value = !calendarCollapsed.value
  localStorage.setItem('wb.calendar.collapsed', calendarCollapsed.value ? '1' : '0')
}

const toggleAgent = () => {
  agentCollapsed.value = !agentCollapsed.value
  localStorage.setItem('wb.agent.collapsed', agentCollapsed.value ? '1' : '0')
}

const data = ref<WorkbenchCalendarVO>({
  year: new Date().getFullYear(),
  month: new Date().getMonth() + 1,
  today: '',
  total: 0,
  days: []
})
const selectedDate = ref('')

const dateKey = (y: number, m: number, d: number) => formatDate(new Date(y, m - 1, d), 'YYYY-MM-DD')

/** 事件按天索引，避免每次渲染都 find 一遍 */
const dayMap = computed(() => {
  const m = new Map<string, CalendarDayVO>()
  for (const d of data.value.days || []) {
    m.set(d.date, d)
  }
  return m
})

const selectedDay = computed(() => (selectedDate.value ? dayMap.value.get(selectedDate.value) || null : null))

// ==================== 对话记录（日历标记 + 当天明细） ====================

/** 当月每天的对话条数：接口只给总数，按来源拆分的两个数字单独查 */
const chatCal = ref<ChatCalendarItemVO[]>([])
const chatMap = computed(() => {
  const m = new Map<string, number>()
  for (const c of chatCal.value || []) {
    m.set(c.date, c.count || 0)
  }
  return m
})

const chatCountOf = (date: string) => chatMap.value.get(date) || 0

/** 选中日按来源拆分的会话数。接口按 source 分页查一次，total 就是当天最后活跃的会话数 */
const dayChat = ref({ agent: 0, kb: 0 })

/**
 * 当天提问次数（角色为「用户」的消息数）。
 *
 * 和下面按来源拆的「会话数」不是一个口径：一次提问算 1，一个会话里可能问很多次。
 * 所以标题写「提问 N 次」，行内写「N 个会话」，别让两个数字看起来该相等。
 */
const chatDayCount = computed(() =>
  selectedDate.value ? chatCountOf(selectedDate.value) : 0
)

interface ChatRow {
  key: string
  label: string
  count: number
  /** 口径不同：接口按来源查出的是会话数，兜底的总数是提问次数 */
  unit: string
  path: string
  icon: string
}

const chatRows = computed<ChatRow[]>(() => {
  const d = selectedDate.value
  if (!d) {
    return []
  }
  const rows: ChatRow[] = []
  if (dayChat.value.agent > 0) {
    rows.push({
      key: 'agent',
      label: '经营助手',
      count: dayChat.value.agent,
      unit: '个会话',
      path: '/agent/chat',
      icon: 'ep:chat-dot-round'
    })
  }
  if (dayChat.value.kb > 0) {
    rows.push({
      key: 'kb',
      label: '知识问答',
      count: dayChat.value.kb,
      unit: '个会话',
      path: '/kb/chat',
      icon: 'ep:reading'
    })
  }
  // 拆分查询没拿到结果（接口还没起来）时，退回总数，至少让人知道这天聊过
  if (!rows.length && chatCountOf(d) > 0) {
    rows.push({
      key: 'all',
      label: '全部对话',
      count: chatCountOf(d),
      unit: '次提问',
      path: '/agent/chat',
      icon: 'ep:chat-dot-round'
    })
  }
  return rows
})

const selectedSummary = computed(() => {
  const biz = selectedDay.value?.count || 0
  const chat = chatDayCount.value
  if (!biz && !chat) {
    return selectedDate.value ? '无安排' : ''
  }
  return chat ? `${biz} 项 · 提问 ${chat} 次` : `${biz} 项`
})

/** 会话列表页的 ?date= 用的是同一个格式；点进去就直接看到那天的会话 */
const goChat = (row: ChatRow) => {
  router.push({ path: row.path, query: { date: selectedDate.value } })
}

const pickDay = (cell: { date: string; count: number; chatCount: number }) => {
  if (cell.count > 0 || cell.chatCount > 0) {
    selectedDate.value = cell.date
  }
}

const loadChatCalendar = async (year: number, month: number) => {
  if (!canViewChatHistory) {
    chatCal.value = []
    return
  }
  try {
    chatCal.value = (await getChatCalendar(formatDate(new Date(year, month - 1, 1), 'YYYY-MM'))) || []
  } catch {
    // 接口没起来时不要影响业务日历本身
    chatCal.value = []
  }
  // 角标是后到的：选中日如果本来是 0 条，watch 里会提前返回，这里补一次拆分查询
  if (selectedDate.value && chatCountOf(selectedDate.value) > 0) {
    loadDayChat(selectedDate.value)
  }
}

const loadDayChat = async (date: string) => {
  dayChat.value = { agent: 0, kb: 0 }
  if (!canViewChatHistory || !date || !chatCountOf(date)) {
    return
  }
  const [agent, kb] = await Promise.all([
    getChatSessionPage({ pageNo: 1, pageSize: 1, source: CHAT_SOURCE.AGENT, date }).catch(() => null),
    getChatSessionPage({ pageNo: 1, pageSize: 1, source: CHAT_SOURCE.KB, date }).catch(() => null)
  ])
  if (date !== selectedDate.value) {
    return
  }
  dayChat.value = { agent: agent?.total || 0, kb: kb?.total || 0 }
}


const selectedDateLabel = computed(() => {
  if (!selectedDate.value) {
    return '选择一天查看安排'
  }
  const [, m, d] = selectedDate.value.split('-')
  return `${Number(m)} 月 ${Number(d)} 日`
})

const isCurrentMonth = computed(() => {
  const now = new Date()
  return data.value.year === now.getFullYear() && data.value.month === now.getMonth() + 1
})

/**
 * 生成月历格子
 *
 * 中国习惯周一起始，所以偏移量按 (dayOfWeek + 6) % 7 算；固定补满 6 行 42 格，
 * 免得切月时卡片高度跳一下。
 */
const cells = computed(() => {
  const { year, month, today } = data.value
  const first = new Date(year, month - 1, 1)
  const offset = (first.getDay() + 6) % 7
  const daysInMonth = new Date(year, month, 0).getDate()
  const list: {
    key: string
    day: number
    date: string
    inMonth: boolean
    count: number
    chatCount: number
  }[] = []

  // 上月尾巴
  const prevDays = new Date(year, month - 1, 0).getDate()
  for (let i = offset - 1; i >= 0; i--) {
    const d = prevDays - i
    const m = month === 1 ? 12 : month - 1
    const y = month === 1 ? year - 1 : year
    list.push({ key: `p${d}`, day: d, date: dateKey(y, m, d), inMonth: false, count: 0, chatCount: 0 })
  }
  // 本月
  for (let d = 1; d <= daysInMonth; d++) {
    const key = dateKey(year, month, d)
    list.push({
      key,
      day: d,
      date: key,
      inMonth: true,
      count: dayMap.value.get(key)?.count || 0,
      chatCount: chatCountOf(key)
    })
  }
  // 下月补齐到 42 格
  let next = 1
  while (list.length < 42) {
    const m = month === 12 ? 1 : month + 1
    const y = month === 12 ? year + 1 : year
    list.push({ key: `n${next}`, day: next, date: dateKey(y, m, next), inMonth: false, count: 0, chatCount: 0 })
    next++
  }
  // today 保留在数据里，避免模板里再取一次本地时间
  void today
  return list
})

const load = async (year?: number, month?: number) => {
  loading.value = true
  try {
    data.value = await getWorkbenchCalendar({ year, month })
    /*
     * 默认选中「今天」——这个卡片的标题就是「今天要干什么」，
     * 默认选中当月第一个有事件的天（可能是上周的）会让人误以为那是今天。
     * 今天没有安排时才退回第一个有事件的天，保证右侧不是一片空白。
     */
    const today = data.value.today
    const hasToday = dayMap.value.has(today)
    const firstWithEvent = data.value.days?.[0]?.date
    if (!selectedDate.value || !dayMap.value.has(selectedDate.value)) {
      selectedDate.value = hasToday ? today : firstWithEvent || today
    }
  } catch {
    data.value = { ...data.value, days: [], total: 0 }
  } finally {
    loading.value = false
  }
  // 对话角标跟着当前展示的月份走（业务日历失败也要尽量标出来，所以放在 finally 之后）
  await loadChatCalendar(data.value.year, data.value.month)
}

const shift = (delta: number) => {
  const y = data.value.year
  const m = data.value.month + delta
  const ny = m < 1 ? y - 1 : m > 12 ? y + 1 : y
  const nm = m < 1 ? 12 : m > 12 ? 1 : m
  selectedDate.value = ''
  load(ny, nm)
}

const backToToday = () => {
  selectedDate.value = ''
  load()
}

watch(
  () => data.value.today,
  (t) => {
    if (t && !selectedDate.value) {
      selectedDate.value = t
    }
  }
)

// 选中日变化：按来源拆一次条数（接口只给当月总数，拆不出来就只能显示总数）
watch(selectedDate, (d) => loadDayChat(d))

onMounted(() => load())

defineExpose({ reload: () => load() })
</script>

<style lang="scss" scoped>
.cal {
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding-bottom: 12px;
    margin-bottom: 12px;
    border-bottom: 1px solid var(--el-border-color-lighter);
  }

  &__title {
    display: flex;
    gap: 8px;
    align-items: center;
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary);
  }

  &__total {
    margin-left: 4px;
    font-size: 12px;
    font-weight: 400;
    color: var(--el-text-color-secondary);
  }

  &__nav {
    display: flex;
    gap: 4px;
    align-items: center;
  }

  &__main {
    flex: 1 1 0;
    min-width: 0;
    display: flex;
    gap: 16px;
  }

  &__agent {
    flex: 0 0 288px;
    display: flex;
    flex-direction: column;
    min-width: 268px;
  }

  &__agent-head {
    display: flex;
    gap: 6px;
    align-items: center;
    padding: 4px 0 8px;
    font-size: 12px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
    cursor: pointer;
    background: none;
    border: none;

    &:hover {
      color: var(--el-text-color-primary, var(--color-palette-303133));
    }
  }

  &__agent-chevron {
    margin-left: auto;
  }

  &__agent-body {
    flex: 1 1 0;
    min-height: 0;
  }

  &__body {
    display: flex;
    gap: 16px;
    /* 三栏都要有足够高度：月历只有 5 行时（当月恰好 31 天且 1 号是周五）整张卡片
       会被压到 130px，经营助手的引导卡片就只剩一条缝，用户看不到「怎么配」。
       给个下限，让助手的引导内容至少能露出前几段、其余靠内部滚动。 */
    min-height: 348px;

    @media (max-width: 1100px) {
      flex-direction: column;

      .cal__main {
        flex-direction: column;
      }

      :deep(.ap) {
        width: 100%;
        max-width: none;
        padding-top: 12px;
        padding-left: 0;
        border-top: 1px solid var(--el-border-color-lighter);
        border-left: 0;
      }
    }
  }

  /* ============ 月历 ============ */
  &__grid {
    display: grid;
    /* 三栏等分：原来是固定 320px，把右边两栏挤在一起（用户反馈「左侧拥挤」） */
    flex: 1 1 0;
    min-width: 268px;
    grid-template-columns: repeat(7, 1fr);
    gap: 4px;
  }

  &__week {
    padding: 4px 0;
    font-size: 11px;
    color: var(--el-text-color-secondary);
    text-align: center;
  }

  &__cell {
    position: relative;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    height: 40px;
    border-radius: 8px;
    transition: background 0.12s ease;

    &.is-out {
      visibility: hidden;
    }

    &.has-event {
      cursor: pointer;
      background: var(--el-color-primary-light-9);
    }

    &.has-event:hover {
      background: var(--el-color-primary-light-8);
    }

    &.is-active {
      background: var(--el-color-primary-light-8);
      outline: 1px solid var(--el-color-primary-light-5);
    }

    &.is-today .cal__num {
      color: var(--color-palette-ffffff);
      background: var(--el-color-primary);
    }
  }

  &__num {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 20px;
    height: 20px;
    font-size: 12px;
    color: var(--el-text-color-regular);
    border-radius: 50%;
  }

  /* 当天事项数：一个点 + 数字，一眼就是「这天 N 件事」 */
  &__marks {
    display: flex;
    gap: 4px;
    align-items: center;
    height: 10px;
  }

  &__count {
    display: flex;
    gap: 4px;
    align-items: center;
    height: 10px;
    font-size: 9px;
    line-height: 1;
    color: var(--el-color-primary);

    i {
      width: 3px;
      height: 3px;
      background: var(--el-color-primary);
      border-radius: 50%;
    }
  }

  /* 对话条数：和业务事件的圆点分开配色，避免被当成「同一天 12 件事」 */
  &__chat {
    display: inline-flex;
    gap: 1px;
    align-items: center;
    height: 10px;
    font-size: 9px;
    line-height: 1;
    color: var(--el-color-info);
  }

  /* 事件清单里的分组标题（对话记录那一组） */
  &__group {
    padding: 8px 4px 4px;
    margin-top: 4px;
    font-size: 11px;
    color: var(--el-text-color-placeholder);
    border-top: 1px dashed var(--el-border-color-lighter);
  }

  /* ============ 事件清单 ============ */
  &__list {
    /* 不再是「吃掉全部剩余宽度」，而是和助手栏各占一半：
       事件清单内容通常很短，全给它等于浪费 */
    flex: 1 1 0;
    min-width: 176px;
  }

  &__list-head {
    display: flex;
    justify-content: space-between;
    margin-bottom: 8px;
    font-size: 12px;
    color: var(--el-text-color-regular);
  }

  &__list-count {
    color: var(--el-text-color-secondary);
  }

  &__empty {
    display: flex;
    flex-direction: column;
    gap: 4px;
    align-items: center;
    justify-content: center;
    padding: 16px 0;
    color: var(--el-text-color-placeholder);

    p {
      margin: 0;
      font-size: 12px;
    }
  }

  &__items {
    max-height: 208px;
    overflow-y: auto;
  }

  &__item {
    display: flex;
    gap: 8px;
    align-items: flex-start;
    padding: 8px 4px;
    border-radius: 8px;

    &:hover {
      background: var(--el-fill-color-light);
    }

    &.is-clickable {
      cursor: pointer;
    }

    &.is-clickable:hover .cal__item-go {
      color: var(--el-color-primary);
    }
  }

  &__item-go {
    flex: 0 0 auto;
    margin-top: 12px;
    color: var(--el-text-color-placeholder);
    transition: color 0.12s ease;
  }

  &__item-icon {
    display: flex;
    flex: 0 0 24px;
    align-items: center;
    justify-content: center;
    width: 24px;
    height: 24px;
    margin-top: 4px;
    border-radius: 8px;

    &.is-primary {
      color: var(--el-color-primary);
      background: var(--el-color-primary-light-9);
    }

    &.is-warning {
      color: var(--el-color-warning);
      background: var(--el-color-warning-light-9);
    }

    &.is-success {
      color: var(--el-color-success);
      background: var(--el-color-success-light-9);
    }

    &.is-info {
      color: var(--el-color-info);
      background: var(--el-color-info-light-9);
    }
  }

  &__item-main {
    flex: 1;
    min-width: 0;
  }

  &__item-title {
    overflow: hidden;
    font-size: 13px;
    color: var(--el-text-color-primary);
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__item-sub {
    font-size: 11px;
    color: var(--el-text-color-secondary);
  }
}

/* 空状态提示：原先用的是偏浅的硬编码灰，白底上对比度只有 2.0（WCAG 不足 3:1）。
   改用 element 语义变量，亮色/暗色各自取对应值。 */
.cal__empty {
  color: var(--el-text-color-secondary);

  p {
    color: var(--el-text-color-secondary);
  }
}
</style>