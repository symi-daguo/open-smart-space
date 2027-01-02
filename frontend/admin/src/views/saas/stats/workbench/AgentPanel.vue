<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="ap">
    <div class="ap__head">
      <div class="ap__title">
        <Icon icon="ep:chat-dot-round" :size="14" />
        <span>经营助手</span>
        <el-tag v-if="status?.available" size="small" type="success" effect="plain">
          {{ status.model }}
        </el-tag>
      </div>
      <div class="ap__head-actions">
        <!--
          面板只有 288px 宽，长回答（带表格/清单）在这里读很憋。给一个出口：
          到独立对话页打开，那边有完整宽度 + 左侧历史会话列表。
        -->
        <el-button
          v-if="canViewChatHistory"
          link
          size="small"
          title="在新页面打开"
          @click="expand"
        >
          <Icon icon="ep:full-screen" :size="13" />
        </el-button>
        <el-button v-if="messages.length" link size="small" @click="clear">
          <Icon icon="ep:delete" :size="12" />
        </el-button>
      </div>
    </div>

    <div ref="listRef" class="ap__list">
      <ChatMessageList
        :messages="messages"
        :thinking="pending"
        thinking-text="正在分析看板数据…"
        :foldable-steps="false"
        :confirming="confirming"
        compact
        @confirm="confirmAction"
        @cancel="dropAction"
      >
        <template #empty>
<TableEmptyState>
          <!--
            首屏只放一句简短引导 + 快捷问题。
            之前首屏就挂一条橙色警告条（「模型配置处于关闭状态」），一进来就是告警色，
            观感像出错了 —— 其实只是还没配。未配置这件事放在正文下面用浅灰小字轻描一句就够，
            真正的配置说明等用户**真的提问**之后再给（那时他才需要）。
          -->
          <div class="ap__welcome">
            <p class="ap__welcome-title">有什么想了解的，直接问我就行</p>
            <p class="ap__welcome-sub">
              能查库存/客户/项目/设备，能建客户、登记收支；改动类操作会先让你确认
            </p>
            <p v-if="!statusLoading && !status?.available" class="ap__welcome-note">
              还没接入模型，提问后会告诉你怎么配
            </p>
            <div class="ap__chips">
              <button v-for="q in QUICK_ASKS" :key="q" @click="ask(q)">{{ q }}</button>
            </div>
          </div>
        </TableEmptyState>
</template>
      </ChatMessageList>
    </div>

    <div class="ap__input">
      <el-input
        v-model="draft"
        type="textarea"
        :rows="2"
        resize="none"
        maxlength="500"
        placeholder="问点什么，比如「今天先做哪几件」"
        @keydown.enter.exact.prevent="ask()"
      />
      <el-button
        class="ap__send"
        type="primary"
        :loading="pending"
        :disabled="!draft.trim()"
        @click="ask()"
      >
        发送
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 经营助手（首页日历右侧的那块空白）
 *
 * 定位：**只读问答**。后端把当前看板的今日/本月指标、日程、风险预警、在建项目
 * 注入 system prompt，模型基于这些回答「今天先做什么」「哪些项目拖期」这类问题。
 *
 * 为什么不给它写权限：
 *   改数据、下单、发凭证都不可逆，一个会瞎编的模型不该有这些能力。
 *   真要写操作，走已有的 AgentToolHandler 网关（那边有 API Key 鉴权 + 审计日志）。
 *
 * 未配置模型时的处理（v0.1.68 改过）：
 *   原来把输入框藏起来，只留一行说明。用户反馈「想先试试」，而且光看一行字不会配。
 *   现在输入框照常可用，发出去后端返回一张引导卡片：
 *   怎么配 + 默认能读什么范围 + 明确不能做什么（含删除/批量删除）+ 怎么调整权限。
 */
import { nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  CHAT_SOURCE,
  chatWithAgent,
  executeAgentTool,
  getAgentStatus,
  getChatSessionMessages,
  getChatSessionPage,
  type AgentStatusVO,
  type AgentPendingVO
} from '@/api/saas/agent/chat'
import ChatMessageList from '@/components/AgentChat/ChatMessageList.vue'
import { mapApiMessage, type ChatMsg } from '@/components/AgentChat/types'
import { checkPermi } from '@/utils/permission'

/** 消息：普通消息只有 content；引导消息带 guide；工具轮次带 steps / pending */
type ChatItem = ChatMsg

defineOptions({ name: 'AgentPanel' })

/** 快捷问题：覆盖「今天先做什么 / 快到期项目 / 本月 / 风险」几个最常问的角度 */
const QUICK_ASKS = ['今天先做什么？', '哪些项目快到期？', '本月经营情况怎么样？', '有哪些风险要注意？']

const router = useRouter()

/** 会话历史与独立对话页要求 saas:agent:chat:query；无权限时不拉历史、不提示 403 */
const canViewChatHistory = checkPermi(['saas:agent:chat:query'])

const status = ref<AgentStatusVO | null>(null)
const statusLoading = ref(true)
const messages = ref<ChatItem[]>([])
const draft = ref('')
const pending = ref(false)
/** 确认执行中：单独一个状态，避免和「正在提问」的 loading 互相干扰 */
const confirming = ref(false)
const listRef = ref<HTMLElement>()
/** 当前会话 id：续会话用。首次提问不传，后端创建后回传 */
const sessionId = ref<string | number>()

const scrollToBottom = async () => {
  await nextTick()
  const el = listRef.value
  if (el) {
    el.scrollTop = el.scrollHeight
  }
}

/** 在新页面打开（完整宽度的独立对话页，带历史会话列表） */
const expand = () => {
  router.push('/agent/chat')
}

const ask = async (preset?: string) => {
  const text = (preset ?? draft.value).trim()
  if (!text || pending.value) {
    return
  }
  draft.value = ''
  messages.value.push({ role: 'user', content: text })
  pending.value = true
  await scrollToBottom()
  try {
    /*
     * history 只传 role + content。
     *
     * 不能直接把 messages.value 传过去 —— 里面的 assistant 消息还带 steps / pending，
     * 后端按字符串映射解析会直接 500（实测报「请求失败：系统异常」）。
     * 历史只需要「说过什么」，工具过程不用重放。
     */
    const history = messages.value
      .slice(0, -1)
      .map((m) => ({ role: m.role, content: m.content }))
    const res = await chatWithAgent({ message: text, history, sessionId: sessionId.value })
    if (res.sessionId !== undefined && res.sessionId !== null) {
      sessionId.value = res.sessionId
    }
    if (res.guide) {
      // 未配置模型：把引导渲染成卡片（配置步骤 / 可读范围 / 禁止项 / 调整方法）
      messages.value.push({ role: 'assistant', content: '', guide: res.guide })
      // 引导要**从顶部看起**：它第一段就是「怎么配置」，滚到底会先看到禁止项，
      // 用户会以为这是在报错而不是在教怎么配
      await nextTick()
      listRef.value?.scrollTo({ top: 0 })
      return
    } else {
      messages.value.push({
        role: 'assistant',
        content: res.ok ? String(res.answer || '') : String(res.message || '助手没有返回内容'),
        steps: res.steps,
        pending: res.pending
      })
    }
  } catch (e: any) {
    messages.value.push({
      role: 'assistant',
      content: '请求失败：' + (e?.message || '未知错误')
    })
  } finally {
    pending.value = false
    await scrollToBottom()
  }
}

/**
 * 确认执行一条挂起的写操作
 *
 * 参数用后端当时返回的那份（act.args），不重新问模型 ——
 * 重新生成就可能出现「你确认的是张三、实际建的是李四」。
 */
const confirmAction = async (msg: ChatItem, act: AgentPendingVO) => {
  if (confirming.value) {
    return
  }
  confirming.value = true
  try {
    const res = await executeAgentTool({ toolName: act.toolName, args: act.args })
    // 执行完从待确认列表里摘掉，避免重复点
    msg.pending = (msg.pending || []).filter((x) => x !== act)
    messages.value.push({
      role: 'assistant',
      content: res.ok
        ? String(res.answer || '已执行')
        : '执行失败：' + String(res.message || '未知错误'),
      steps: [{ tool: act.toolName, label: act.label, ok: !!res.ok, note: res.ok ? '已执行' : '失败' }]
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
const dropAction = (msg: ChatItem, act: AgentPendingVO) => {
  msg.pending = (msg.pending || []).filter((x) => x !== act)
}

const clear = () => {
  messages.value = []
  // 开新会话：不传 sessionId，后端下次提问时新建
  sessionId.value = undefined
}

/**
 * 恢复最近一次会话
 *
 * 面板在首页，用户一天里会反复关标签页再打开。之前在内存里存消息，
 * 一刷新就全没了；现在会话在后端，回来时把最近一段接上。
 *
 * 静默失败：接口没起来时面板要能照常提问，不能因为「拉历史失败」把人挡在外面。
 */
const restoreLatest = async () => {
  if (!canViewChatHistory) {
    return
  }
  try {
    const page = await getChatSessionPage({
      pageNo: 1,
      pageSize: 1,
      source: CHAT_SOURCE.AGENT
    })
    const latest = page?.list?.[0]
    if (!latest) {
      return
    }
    const rows = await getChatSessionMessages(latest.id)
    sessionId.value = latest.id
    messages.value = (rows || []).map(mapApiMessage)
    await scrollToBottom()
  } catch {
    /* 拉不到历史就当新会话，不打断提问 */
  }
}

onMounted(async () => {
  try {
    status.value = await getAgentStatus()
  } catch {
    status.value = { available: false, reason: '无法读取助手配置' }
  } finally {
    statusLoading.value = false
  }
  await restoreLatest()
})
</script>

<style lang="scss" scoped>
.ap {
  display: flex;
  flex: 1 1 0;
  flex-direction: column;
  min-width: 288px;
  /*
   * 明确高度（不是 min-height）：实测父容器被 el-card 的内容高度约束，
   * 只写 min-height 时助手区仍然被压到 130px，引导卡片落在滚动区外看不见。
   * 写死 348px + 内部滚动，才能保证「配置引导」在默认状态就能露出前几段。
   */
  height: 348px;
  padding-left: 16px;
  border-left: 1px solid var(--el-border-color-lighter);
}

.ap__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  margin-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.ap__title {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.ap__head-actions {
  display: flex;
  gap: 2px;
  align-items: center;
}

.ap__list {
  flex: 1;
  overflow-y: auto;
}

.ap__welcome {
  padding: 8px 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  /* 窄栏里长句要跟着宽度换行，不能撑出横向滚动 */
  overflow-wrap: anywhere;
}

.ap__welcome-title {
  margin: 0 0 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.ap__welcome-sub {
  margin: 0;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.ap__welcome-note {
  margin: 4px 0 0;
  font-size: 11px;
  line-height: 1.5;
  color: var(--el-text-color-placeholder);
}

.ap__chips {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-start;
  margin-top: 8px;

  button {
    padding: 4px 12px;
    font-size: 12px;
    color: var(--el-color-primary);
    cursor: pointer;
    background: var(--el-color-primary-light-9);
    border: 1px solid var(--el-color-primary-light-7);
    border-radius: 12px;

    &:hover {
      background: var(--el-color-primary-light-8);
    }
  }
}

/*
 * 下方到 .ap__input 之间的样式（消息气泡 / 工具步骤 / 确认卡 / Markdown 排版）
 * 已随渲染逻辑一起搬到 components/AgentChat/ChatMessageList.vue。
 * 那个组件用 is-compact 类承接这里的窄栏字号，面板只需传 compact。
 */
.ap__input {
  display: flex;
  gap: 8px;
  /* 按钮和输入框**等高**（stretch）：原来 flex-end 让按钮贴在左下角，高度对不齐 */
  align-items: stretch;
  padding-top: 8px;
  margin-top: 4px;
  border-top: 1px solid var(--el-border-color-lighter);

  :deep(.el-textarea__inner) {
    font-size: 12px;
  }
}

.ap__send {
  /* 跟着输入框拉伸（父级 align-items: stretch），高度不用自己算 */
  height: auto;
  min-width: 62px;
  padding: 0 16px;
}

/* 与 agent/chat 保持一致：提示语用 secondary，不用 placeholder */
.ac__welcome-note {
  color: var(--el-text-color-secondary);
}
</style>