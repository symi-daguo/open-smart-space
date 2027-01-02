<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="ac">
    <aside class="ac__side">
      <SessionList
        ref="sessionListRef"
        :source="CHAT_SOURCE.AGENT"
        :active-id="sessionId"
        :date="initDate"
        @select="openSession"
        @deleted="onSessionDeleted"
      />
    </aside>

    <section class="ac__main">
      <header class="ac__head">
        <div class="ac__title">
          <Icon icon="ep:chat-dot-round" :size="16" />
          <span class="ac__title-text">{{ currentTitle || '新对话' }}</span>
          <el-tag v-if="status?.available" size="small" type="success" effect="plain">
            {{ status.model }}
          </el-tag>
        </div>
        <el-button size="small" :disabled="thinking" @click="newChat">
          <Icon icon="ep:plus" :size="12" style="margin-right: 4px" />新对话
        </el-button>
      </header>

      <div ref="threadRef" class="ac__thread">
        <ChatMessageList
          :messages="messages"
          :thinking="thinking"
          thinking-text="正在分析看板数据…"
          :confirming="confirming"
          @confirm="confirmAction"
          @cancel="dropAction"
        >
          <template #empty>
<TableEmptyState>
            <div class="ac__welcome">
              <p class="ac__welcome-title">有什么想了解的，直接问我就行</p>
              <p class="ac__welcome-sub">
                能查库存/客户/项目/设备，能建客户、登记收支；改动类操作会先让你确认
              </p>
              <p v-if="!statusLoading && !status?.available" class="ac__welcome-note">
                还没接入模型，提问后会告诉你怎么配
              </p>
              <div class="ac__chips">
                <button v-for="q in QUICK_ASKS" :key="q" @click="ask(q)">{{ q }}</button>
              </div>
            </div>
          </TableEmptyState>
</template>
        </ChatMessageList>
      </div>

      <div class="ac__archive">
        <el-select
          v-model="customerId"
          filterable
          remote
          clearable
          :remote-method="searchCustomers"
          :loading="customerLoading"
          placeholder="归档到客户（可选）"
          class="ac__archive-select"
          @change="onCustomerChange"
        >
          <el-option
            v-for="c in customerOptions"
            :key="c.id"
            :label="`${c.name}${c.phone ? ' · ' + c.phone : ''}`"
            :value="String(c.id)"
          />
        </el-select>
        <el-select
          v-model="projectId"
          filterable
          remote
          clearable
          :remote-method="searchProjects"
          :loading="projectLoading"
          placeholder="归档到项目（可选）"
          class="ac__archive-select"
        >
          <el-option
            v-for="p in projectOptions"
            :key="p.id"
            :label="`${p.name}${p.projectNo ? ' · ' + p.projectNo : ''}`"
            :value="String(p.id)"
          />
        </el-select>
        <span v-if="customerId || projectId" class="ac__archive-hint">本次问答将归档到所选客户/项目</span>
      </div>

      <div class="ac__input">
        <el-input
          v-model="draft"
          type="textarea"
          :rows="2"
          resize="none"
          maxlength="500"
          placeholder="问点什么，比如「今天先做哪几件」。Enter 发送，Shift+Enter 换行"
          @keydown.enter.exact.prevent="ask()"
        />
        <el-button
          class="ac__send"
          type="primary"
          :loading="thinking"
          :disabled="!draft.trim()"
          @click="ask()"
        >
          发送
        </el-button>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
/**
 * 经营助手 · 独立对话页
 *
 * 和首页悬浮面板（AgentPanel）是同一套能力，区别只有两处：
 *   1. 有左侧会话列表，能翻历史（面板只有最新一段）
 *   2. 消息区更高，工具步骤默认折叠，回答里的表格/清单能完整展开
 *
 * 会话 id 的流转：首次提问不带 sessionId → 后端创建并回传 → 之后每次带上它。
 * 「新对话」按钮只清本地状态，不调后端 —— 用户点了新对话又没提问，不该留一条空会话。
 */
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import {
  CHAT_SOURCE,
  chatWithAgent,
  executeAgentTool,
  getAgentStatus,
  getChatSessionMessages,
  type AgentChatSessionVO,
  type AgentPendingVO,
  type AgentStatusVO
} from '@/api/saas/agent/chat'
import ChatMessageList from '@/components/AgentChat/ChatMessageList.vue'
import SessionList from '@/components/AgentChat/SessionList.vue'
import { mapApiMessage, type ChatMsg } from '@/components/AgentChat/types'
import { getCustomerPage } from '@/api/saas/customer'
import { getProjectPage } from '@/api/saas/project'

defineOptions({ name: 'SaasAgentChat' })

/** 快捷问题：三条覆盖「今天/本月/风险」三个最常问的角度（与悬浮面板保持一致） */
const QUICK_ASKS = ['今天先做哪几件？', '本月经营情况怎么样？', '有哪些风险要注意？']

const route = useRoute()

const status = ref<AgentStatusVO | null>(null)
const statusLoading = ref(true)
const messages = ref<ChatMsg[]>([])
const draft = ref('')
/** 等后端回答中 */
const thinking = ref(false)
/** 确认执行中：单独一个状态，避免和「正在提问」的 loading 互相干扰 */
const confirming = ref(false)

const sessionId = ref<string | number>()
const currentTitle = ref('')
const sessionListRef = ref<InstanceType<typeof SessionList>>()
const threadRef = ref<HTMLElement>()

/** 归档目标：客户 / 项目均可单独选，留空则不归档 */
const customerId = ref<string>('')
const projectId = ref<string>('')
const customerOptions = ref<any[]>([])
const projectOptions = ref<any[]>([])
const customerLoading = ref(false)
const projectLoading = ref(false)

const searchCustomers = async (kw?: string) => {
  customerLoading.value = true
  try {
    const data = await getCustomerPage({ pageNo: 1, pageSize: 50, name: kw || undefined })
    customerOptions.value = data?.list || []
  } catch {
    customerOptions.value = []
  } finally {
    customerLoading.value = false
  }
}
const searchProjects = async (kw?: string) => {
  projectLoading.value = true
  try {
    const data = await getProjectPage({
      pageNo: 1,
      pageSize: 50,
      name: kw || undefined,
      customerId: customerId.value || undefined
    })
    projectOptions.value = data?.list || []
  } catch {
    projectOptions.value = []
  } finally {
    projectLoading.value = false
  }
}
const onCustomerChange = () => {
  // 更换客户后清空项目选择，并按新客户重拉项目列表
  projectId.value = ''
  searchProjects('')
}

/** 从工作日历点进来时带 ?date=，列表按这天筛 */
const initDate = computed(() => {
  const d = route.query.date
  return typeof d === 'string' ? d : ''
})

/**
 * 滚到底，但只在用户本来就在底部时才滚。
 * 忘了这个判断的后果：用户上滑翻历史，每来一条新消息就被拽回底部，根本没法读。
 */
const nearBottom = () => {
  const el = threadRef.value
  if (!el) {
    return true
  }
  return el.scrollTop + el.clientHeight >= el.scrollHeight - 40
}

const scrollToBottom = async (force = false) => {
  const stick = force || nearBottom()
  await nextTick()
  const el = threadRef.value
  if (el && stick) {
    el.scrollTop = el.scrollHeight
  }
}

const loadMessages = async (id: string | number) => {
  const rows = await getChatSessionMessages(id)
  messages.value = (rows || []).map(mapApiMessage)
  await scrollToBottom(true)
}

const openSession = async (s: AgentChatSessionVO) => {
  if (thinking.value) {
    return
  }
  sessionId.value = s.id
  currentTitle.value = s.title || ''
  messages.value = []
  customerId.value = s.customerId != null ? String(s.customerId) : ''
  projectId.value = s.projectId != null ? String(s.projectId) : ''
  try {
    await loadMessages(s.id)
  } catch {
    // 接口没起来时不要卡在空白：提示一句，用户还能继续提问开新会话
    messages.value = [{ role: 'assistant', content: '历史消息加载失败，请稍后重试。' }]
  }
}

const newChat = () => {
  sessionId.value = undefined
  currentTitle.value = ''
  messages.value = []
  draft.value = ''
}

const onSessionDeleted = (id: string | number) => {
  if (String(id) === String(sessionId.value)) {
    newChat()
  }
}

const ask = async (preset?: string) => {
  const text = (preset ?? draft.value).trim()
  if (!text || thinking.value) {
    return
  }
  draft.value = ''
  messages.value.push({ role: 'user', content: text })
  thinking.value = true
  await scrollToBottom()

  try {
    /*
     * history 只传 role + content。
     *
     * 不能直接把 messages 传过去：里面的 assistant 消息还带 steps / pending / refs，
     * 后端按字符串映射解析会直接 500。历史只需要「说过什么」，工具过程不用重放。
     * 续会话时也要传 —— 后端拿 history 拼上下文（sessionId 只用来把消息落进同一个会话），
     * 不传的话模型会「忘了前面说过什么」。
     */
    const history = messages.value
      .slice(0, -1)
      .filter((m) => m.content)
      .map((m) => ({ role: m.role, content: m.content }))
    const res = await chatWithAgent({
      message: text,
      history,
      sessionId: sessionId.value,
      customerId: customerId.value || undefined,
      projectId: projectId.value || undefined
    })

    if (res.sessionId !== undefined && res.sessionId !== null) {
      sessionId.value = res.sessionId
    }
    if (!currentTitle.value) {
      currentTitle.value = res.sessionTitle || text.slice(0, 24)
    }

    if (res.guide) {
      messages.value.push({ role: 'assistant', content: '', guide: res.guide })
    } else {
      messages.value.push({
        role: 'assistant',
        content: res.ok ? String(res.answer || '') : String(res.message || '助手没有返回内容'),
        steps: res.steps,
        pending: res.pending,
        archived: res.archived
      })
    }
  } catch (e: any) {
    messages.value.push({
      role: 'assistant',
      content: '请求失败：' + (e?.message || '未知错误')
    })
  } finally {
    thinking.value = false
    await scrollToBottom()
    // 首次提问后后端才建会话，列表要刷新一次才看得到；续会话时也顺带更新排序和预览
    sessionListRef.value?.reload()
  }
}

/**
 * 确认执行一条挂起的写操作
 *
 * 参数用后端当时返回的那份（act.args），不重新问模型 ——
 * 重新生成就可能出现「你确认的是张三、实际建的是李四」。
 */
const confirmAction = async (msg: ChatMsg, act: AgentPendingVO) => {
  if (confirming.value) {
    return
  }
  confirming.value = true
  try {
    const res = await executeAgentTool({ toolName: act.toolName, args: act.args })
    msg.pending = (msg.pending || []).filter((x) => x !== act)
    messages.value.push({
      role: 'assistant',
      content: res.ok
        ? String(res.answer || '已执行')
        : '执行失败：' + String(res.message || '未知错误'),
      steps: [
        { tool: act.toolName, label: act.label, ok: !!res.ok, note: res.ok ? '已执行' : '失败' }
      ]
    })
    await scrollToBottom()
  } catch (e: any) {
    messages.value.push({
      role: 'assistant',
      content: '执行失败：' + (e?.message || '未知错误')
    })
    await scrollToBottom()
  } finally {
    confirming.value = false
  }
}

/** 取消：只从列表移除，不调后端 —— 挂起动作本来就没执行 */
const dropAction = (msg: ChatMsg, act: AgentPendingVO) => {
  msg.pending = (msg.pending || []).filter((x) => x !== act)
}

onMounted(async () => {
  searchCustomers('')
  searchProjects('')
  try {
    status.value = await getAgentStatus()
  } catch {
    status.value = { available: false, reason: '无法读取助手配置' }
  } finally {
    statusLoading.value = false
  }
})
</script>

<style lang="scss" scoped>
.ac {
  display: flex;
  height: calc(100vh - 100px);
  padding: 8px;
  overflow: hidden;
}

.ac__side {
  flex: 0 0 280px;
  width: 280px;
  height: 100%;
  overflow: hidden;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.ac__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  height: 100%;
  margin-left: 8px;
  overflow: hidden;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.ac__head {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: space-between;
  padding: 10px 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.ac__title {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.ac__title-text {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.ac__thread {
  flex: 1;
  min-height: 0;
  padding: 16px;
  overflow-y: auto;
}

.ac__welcome {
  max-width: 520px;
  margin: 24px auto;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.ac__welcome-title {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.ac__welcome-sub {
  margin: 0;
  font-size: 12px;
  line-height: 1.7;
}

.ac__welcome-note {
  margin: 6px 0 0;
  font-size: 12px;
  /* 提示文字用 secondary（var(--color-palette-909399)，白底对比 ≈3.5）；placeholder 是最浅一档（var(--color-palette-a8abb2)，对比仅 2.0），
     那是给输入框占位符用的，不该拿来当正文提示 */
  color: var(--el-text-color-secondary);
}

.ac__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
  margin-top: 16px;

  button {
    padding: 6px 14px;
    font-size: 12px;
    color: var(--el-color-primary);
    cursor: pointer;
    background: var(--el-color-primary-light-9);
    border: 1px solid var(--el-color-primary-light-7);
    border-radius: 14px;

    &:hover {
      background: var(--el-color-primary-light-8);
    }
  }
}

.ac__archive {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 8px 16px 0;
}

.ac__archive-select {
  min-width: 180px;
  flex: 1;
}

.ac__archive-hint {
  width: 100%;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ac__input {
  display: flex;
  flex: 0 0 auto;
  gap: 8px;
  align-items: stretch;
  padding: 10px 16px 14px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.ac__send {
  height: auto;
  min-width: 72px;
  padding: 0 20px;
}

/* 窄屏：会话列表让位，改成上下堆叠会太挤，直接收窄 */
@media (max-width: 900px) {
  .ac__side {
    flex: 0 0 220px;
    width: 220px;
  }
}
</style>
