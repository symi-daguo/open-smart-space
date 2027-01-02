<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="kb-chat">
    <!-- 左侧会话列表：历史问答要能翻回来，否则关掉页面等于全丢 -->
    <aside class="kb-chat__side">
      <SessionList
        ref="sessionListRef"
        :source="CHAT_SOURCE.KB"
        :active-id="sessionId"
        :date="initDate"
        @select="openSession"
        @deleted="onSessionDeleted"
      />
    </aside>

    <div class="kb-chat__main">
      <ContentWrap>
        <div class="kb-bar">
          <el-select v-model="configId" placeholder="选择知识库" class="kb-sel" @change="onSwitch">
            <el-option v-for="c in configs" :key="c.id" :label="c.name" :value="c.id!" />
          </el-select>
          <span class="kb-meta">
            {{ configs.length ? '答案来自品牌自己的知识库，仅供参考' : '还没有可用的知识库配置' }}
          </span>
          <el-button class="kb-new" size="small" :disabled="asking" @click="newChat">
            <Icon icon="ep:plus" :size="12" style="margin-right: 4px" />新对话
          </el-button>
        </div>

        <div v-if="!configs.length" class="kb-empty">
          暂无可用知识库。请先到「知识库配置」里添加一套（引擎部署在品牌方侧，这里只填连接信息）。
        </div>

        <div v-else ref="scrollRef" class="kb-thread">
          <div v-for="(m, i) in messages" :key="i" class="kb-msg" :class="'is-' + m.role">
            <div class="kb-bubble">
              <div class="kb-text">{{ m.content }}</div>
              <div v-if="isKeywordMode(m)" class="kb-mode">
                <el-tag type="info" size="small" effect="plain">当前为关键词检索模式</el-tag>
              </div>
              <div v-if="m.refs?.length" class="kb-refs">
                <div class="kb-refs-title">引用来源 {{ m.refs.length }} 条</div>
                <div v-for="(r, ri) in m.refs" :key="ri" class="kb-ref">
                  <span class="kb-ref-idx">{{ ri + 1 }}</span>
                  <span class="kb-ref-name">{{ r.knowledgeTitle || r.title || '未命名文档' }}</span>
                  <span v-if="r.score != null" class="kb-ref-score">
                    {{ formatPercent(r.score, false) }}
                  </span>
                </div>
              </div>
              <div v-if="m.costMs" class="kb-cost">耗时 {{ (m.costMs / 1000).toFixed(1) }}s</div>
            </div>
          </div>
          <div v-if="!messages.length" class="kb-hint">
            问点什么吧。比如「XX 型号的额定功率是多少」「安装要注意什么」。
          </div>
        </div>

        <div class="kb-input">
          <el-input
            v-model="query"
            type="textarea"
            :rows="2"
            resize="none"
            placeholder="输入问题，Enter 发送，Shift+Enter 换行"
            :disabled="asking"
            @keydown.enter.exact.prevent="onAsk"
          />
          <el-button type="primary" :loading="asking" class="kb-send" @click="onAsk">发送</el-button>
        </div>
      </ContentWrap>
    </div>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'SaasKbChat' })

import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ContentWrap } from '@/components/ContentWrap'
import { askKb, getKbEnabledConfigs, type BrandKbAnswerVO, type BrandKbConfigVO } from '@/api/saas/kb'
import { CHAT_SOURCE, getChatSessionMessages, type AgentChatSessionVO } from '@/api/saas/agent/chat'
import SessionList from '@/components/AgentChat/SessionList.vue'
import { formatPercent } from '@/utils/format'

interface Msg {
  role: 'user' | 'bot'
  content: string
  refs?: BrandKbAnswerVO['references']
  costMs?: number
  retrievalMode?: BrandKbAnswerVO['retrievalMode']
  retrievalModeLabel?: string
}

/** 关键词检索：后端明确返回 keyword，或文案里含「关键词」 */
function isKeywordMode(m: Msg) {
  return m.retrievalMode === 'keyword' || (!!m.retrievalModeLabel && m.retrievalModeLabel.includes('关键词'))
}

const route = useRoute()

const configs = ref<BrandKbConfigVO[]>([])
const configId = ref<number>()
const query = ref('')
const asking = ref(false)
const messages = ref<Msg[]>([])
const scrollRef = ref<HTMLElement>()
const sessionListRef = ref<InstanceType<typeof SessionList>>()
/** 当前会话 id：首次提问不传，后端创建后回传，之后每次带上才能续到同一会话 */
const sessionId = ref<string | number>()

/** 从工作日历点进来时带 ?date=，列表按这天筛 */
const initDate = computed(() => {
  const d = route.query.date
  return typeof d === 'string' ? d : ''
})

async function loadConfigs() {
  const data = await getKbEnabledConfigs()
  configs.value = data || []
  if (configs.value.length && !configId.value) {
    configId.value = configs.value[0].id
  }
}

function onSwitch() {
  // 换知识库等于换一套文档，旧会话的引用对不上新库，直接开新会话
  messages.value = []
  sessionId.value = undefined
}

async function scrollToBottom() {
  await nextTick()
  const el = scrollRef.value
  if (el) el.scrollTop = el.scrollHeight
}

/** 接口消息的 role 是数字：1 = 用户 / 2 = 助手；本页用 'bot' 表示助手 */
function toMsg(m: { role: number; content?: string; refs?: any[]; costMs?: number }): Msg {
  return {
    role: m.role === 2 ? 'bot' : 'user',
    content: m.content || '',
    refs: m.refs?.length ? (m.refs as BrandKbAnswerVO['references']) : undefined,
    costMs: m.costMs
  }
}

async function openSession(s: AgentChatSessionVO) {
  if (asking.value) {
    return
  }
  sessionId.value = s.id
  messages.value = []
  try {
    const rows = await getChatSessionMessages(s.id)
    messages.value = (rows || []).map(toMsg)
    await scrollToBottom()
  } catch {
    // 接口没起来时不要卡在空白，提示一句还能继续提问
    messages.value = [{ role: 'bot', content: '历史消息加载失败，请稍后重试。' }]
  }
}

function onSessionDeleted(id: string | number) {
  if (String(id) === String(sessionId.value)) {
    newChat()
  }
}

function newChat() {
  sessionId.value = undefined
  messages.value = []
  query.value = ''
}

async function onAsk() {
  const q = query.value.trim()
  if (!q || asking.value) return
  if (!configId.value) {
    ElMessage.warning('请先选择知识库')
    return
  }
  messages.value.push({ role: 'user', content: q })
  query.value = ''
  scrollToBottom()

  asking.value = true
  try {
    const res = await askKb({ configId: configId.value, query: q, sessionId: sessionId.value })
    if (res?.sessionId !== undefined && res?.sessionId !== null) {
      sessionId.value = res.sessionId
    }
    messages.value.push({
      role: 'bot',
      content: res?.answer || '没有拿到回答',
      refs: res?.references,
      costMs: res?.costMs,
      retrievalMode: res?.retrievalMode,
      retrievalModeLabel: res?.retrievalModeLabel
    })
  } catch (e: any) {
    // 上游连不上时后端会返回业务错误码，这里把消息原样展示，
    // 不吞掉——用户需要知道是「知识库服务连不上」而不是「没搜到」
    messages.value.push({
      role: 'bot',
      content: '提问失败：' + (e?.msg || e?.message || '未知错误')
    })
  } finally {
    asking.value = false
    scrollToBottom()
    // 首次提问后后端才建会话，刷新列表才看得到；续会话时顺带更新排序和预览
    sessionListRef.value?.reload()
  }
}

onMounted(loadConfigs)
</script>

<style lang="scss" scoped>
.kb-chat {
  /*
   * 左右两栏：左侧会话列表固定 280px，右侧问答区吃满剩余宽度。
   * 整页固定高度 + 内部控制滚动（原来是 calc(100vh - 340px) 只给对话区定高，
   * 空状态下整页只有一条，下面大片空白）。
   */
  display: flex;
  gap: 8px;
  height: calc(100vh - 100px);
  padding: 8px;
  overflow: hidden;
}

.kb-chat__side {
  flex: 0 0 280px;
  width: 280px;
  height: 100%;
  overflow: hidden;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.kb-chat__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  height: 100%;

  :deep(.v-content-wrap) {
    display: flex;
    height: 100%;
    margin-bottom: 0 !important;
    flex-direction: column;
  }

  :deep(.v-content-wrap > .el-card__body) {
    display: flex;
    min-height: 0;
    flex: 1;
    flex-direction: column;
  }
}

@media (max-width: 900px) {
  .kb-chat__side {
    flex: 0 0 220px;
    width: 220px;
  }
}

.kb-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border-color, var(--color-palette-ebeef5));
}

.kb-sel { width: 240px; }

.kb-meta {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-new {
  margin-left: auto;
}

.kb-thread {
  flex: 1;
  min-height: 0;
  padding: 16px 4px;
  overflow-y: auto;
}

.kb-msg {
  display: flex;
  margin-bottom: 16px;
}

.kb-msg.is-user { justify-content: flex-end; }

.kb-bubble {
  max-width: 78%;
  padding: 12px 16px;
  background: var(--bg-content, var(--color-palette-f7f8fa));
  border: 1px solid var(--border-color, var(--color-palette-ebeef5));
  border-radius: 8px;
}

.kb-msg.is-user .kb-bubble {
  background: var(--el-color-primary-light-9, var(--color-palette-ecf5ff));
  border-color: var(--el-color-primary-light-7, var(--color-palette-b3d8ff));
}

.kb-text {
  font-size: 14px;
  line-height: 1.7;
  word-break: break-word;
  white-space: pre-wrap;
}

.kb-mode {
  margin-top: 8px;
}

.kb-refs {
  padding-top: 8px;
  margin-top: 12px;
  border-top: 1px dashed var(--border-color, var(--color-palette-e5e7eb));
}

.kb-refs-title {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-6b7280));
}

.kb-ref {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  line-height: 1.9;
  color: var(--text-secondary, var(--color-palette-4b5563));
}

.kb-ref-idx {
  width: 16px;
  height: 16px;
  font-size: 11px;
  line-height: 16px;
  color: var(--el-color-primary, var(--color-palette-409eff));
  text-align: center;
  background: var(--el-color-primary-light-8, var(--color-palette-d9ecff));
  border-radius: 4px;
  flex-shrink: 0;
}

.kb-ref-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kb-ref-score { flex-shrink: 0; }

.kb-cost {
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-9ca3af));
}

.kb-hint,
.kb-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 8px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  text-align: center;
}

.kb-input {
  flex-shrink: 0;
  display: flex;
  gap: 12px;
  align-items: flex-end;
  padding-top: 12px;
  border-top: 1px solid var(--border-color, var(--color-palette-ebeef5));
}

.kb-send { height: 54px; }
</style>
