<template>
  <div class="cml" :class="{ 'is-compact': compact }">
    <!-- 空态交给调用方：悬浮窗要说「能查什么」，独立页要放推荐问题，文案不一样 -->
    <div v-if="!messages.length && !thinking" class="cml__empty">
      <slot name="empty"></slot>
    </div>

    <div v-for="(m, i) in messages" :key="i" class="cml__msg" :class="`is-${m.role}`">
      <AgentGuideCard v-if="m.guide" :guide="m.guide" />
      <template v-else>
        <div class="cml__col">
          <!--
            工具调用过程：让用户看到「它真的去查了」，而不是凭空给出一个数字。
            失败的步骤红色标出来 —— 静默失败比报错更让人不敢信。
            独立页默认收起（一轮可能有七八个工具，铺开会盖住答案），点一下才展开明细。
          -->
          <div v-if="m.steps?.length" class="cml__steps">
            <button v-if="foldableSteps" class="cml__steps-toggle" @click="toggle(i)">
              <Icon icon="ep:magic-stick" :size="12" />
              <span>调用了 {{ m.steps.length }} 个工具</span>
              <Icon :icon="openSet.has(i) ? 'ep:arrow-up' : 'ep:arrow-down'" :size="11" />
            </button>
            <div v-show="!foldableSteps || openSet.has(i)" class="cml__step-list">
              <span
                v-for="(st, si) in m.steps"
                :key="si"
                class="cml__step"
                :class="{ 'is-fail': !st.ok }"
              >
                <Icon :icon="st.ok ? 'ep:check' : 'ep:close'" :size="11" />
                {{ st.label }}
                <em v-if="st.note">{{ st.note }}</em>
              </span>
            </div>
          </div>

          <!--
            助手回答带 Markdown（模型天生这么写），必须渲染；
            用户自己的提问原样显示 —— 他打什么就是什么。
          -->
          <MarkdownView
            v-if="m.content && m.role === 'assistant'"
            class="cml__md"
            :content="m.content"
          />
          <span v-else-if="m.content" class="cml__bubble">{{ m.content }}</span>

          <!-- 引用来源：历史消息里也要能看到，否则回看时不知道答案出自哪份文档 -->
          <div v-if="m.refs?.length" class="cml__refs">
            <div class="cml__refs-title">引用来源 {{ m.refs.length }} 条</div>
            <div v-for="(r, ri) in m.refs" :key="ri" class="cml__ref">
              <span class="cml__ref-idx">{{ ri + 1 }}</span>
              <span class="cml__ref-name">{{ refName(r) }}</span>
              <span v-if="r.score != null" class="cml__ref-score">
                {{ formatPercent(r.score, false) }}
              </span>
            </div>
          </div>

          <!--
            写操作确认卡：设备控制 / 场景下发 / 登记收支不会自动执行。
            这里显示「将要做什么」+ 参数摘要，点确认才真跑。
          -->
          <div v-for="(act, ai) in m.pending || []" :key="ai" class="cml__confirm">
            <div class="cml__confirm-head">
              <Icon icon="ep:warning" :size="13" />
              <span>{{ act.summary || act.label }}</span>
            </div>
            <div class="cml__confirm-actions">
              <el-button size="small" type="primary" :loading="confirming" @click="confirm(m, act)">
                确认执行
              </el-button>
              <el-button size="small" @click="cancel(m, act)">取消</el-button>
            </div>
          </div>

          <div v-if="m.costMs" class="cml__cost">耗时 {{ (m.costMs / 1000).toFixed(1) }}s</div>
          <div v-if="m.archived" class="cml__archive">
            <Icon icon="ep:folder-checked" :size="11" />
            <span>已归档</span>
          </div>
        </div>
      </template>
    </div>

    <div v-if="thinking" class="cml__msg is-assistant">
      <!--
        等 6~20 秒是这个助手的常态（一次提问常触发 3~8 次工具调用）。
        只显示一句不变的话，用户会以为卡死并反复点发送。
        加计时后「时间在走」本身就是反馈；超过 10 秒补一句解释，让人知道它在忙着查东西而不是挂了。
      -->
      <span class="cml__bubble cml__bubble--pending">
        {{ thinkingText }}<template v-if="elapsed >= 3"> · 已等待 {{ elapsed }} 秒</template
        ><template v-if="elapsed >= 10">，正在调用多个工具</template>
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 对话消息列表（悬浮面板与独立对话页共用）
 *
 * 纯展示组件：不自己发请求、不持有消息数组。
 * 「确认执行 / 取消」抛给调用方 —— 因为确认后要往谁的 messages 里追加一条结果，
 * 只有调用方知道（面板和独立页各自持有一份）。
 */
import type { AgentPendingVO } from '@/api/saas/agent/chat'
import { formatPercent } from '@/utils/format'
import AgentGuideCard from '@/views/saas/stats/workbench/AgentGuideCard.vue'
import MarkdownView from '@/components/MarkdownView/index.vue'
import { refName, type ChatMsg } from './types'

const {
  messages,
  thinking = false,
  thinkingText = '正在分析…',
  foldableSteps = true,
  confirming = false,
  compact = false
} = defineProps<{
  messages: ChatMsg[]
  /** 正在等后端回答 */
  thinking?: boolean
  thinkingText?: string
  /** 工具步骤默认收起，点开看明细 */
  foldableSteps?: boolean
  /** 确认按钮 loading */
  confirming?: boolean
  /** 窄栏（悬浮面板）排版：字号和内边距整体压一档 */
  compact?: boolean
}>()

const emit = defineEmits<{
  confirm: [msg: ChatMsg, act: AgentPendingVO]
  cancel: [msg: ChatMsg, act: AgentPendingVO]
}>()

/**
 * 等待秒数 —— 这是「进度反馈」不是精确计时，1 秒一跳足够。
 * 只在 thinking 期间走，结束立刻清零，避免下次提问带上上次的残留秒数。
 */
const elapsed = ref(0)
let elapsedTimer: ReturnType<typeof setInterval> | undefined

const stopElapsed = () => {
  if (elapsedTimer) {
    clearInterval(elapsedTimer)
    elapsedTimer = undefined
  }
}

watch(
  () => thinking,
  (on) => {
    stopElapsed()
    if (!on) {
      elapsed.value = 0
      return
    }
    elapsed.value = 0
    elapsedTimer = setInterval(() => {
      elapsed.value += 1
    }, 1000)
  },
  { immediate: true }
)

// 组件卸载时必须停表：悬浮面板会被反复打开关闭，不清会留下跑着的 interval
onUnmounted(stopElapsed)

/** 展开过工具明细的消息下标 */
const openSet = ref<Set<number>>(new Set())

const toggle = (i: number) => {
  const next = new Set(openSet.value)
  next.has(i) ? next.delete(i) : next.add(i)
  openSet.value = next
}

const confirm = (msg: ChatMsg, act: AgentPendingVO) => emit('confirm', msg, act)
const cancel = (msg: ChatMsg, act: AgentPendingVO) => emit('cancel', msg, act)
</script>

<style lang="scss" scoped>
.cml {
  display: flex;
  flex-direction: column;

  &__empty {
    display: block;
  }

  &__msg {
    display: flex;
    margin-bottom: 16px;

    &.is-user {
      justify-content: flex-end;
    }
  }

  &__col {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    max-width: 88%;
  }

  &__msg.is-user &__col {
    align-items: flex-end;
  }

  &__bubble {
    padding: 10px 14px;
    overflow-wrap: anywhere;
    font-size: 13px;
    line-height: 1.7;
    word-break: break-word;
    white-space: pre-wrap;
    border-radius: 8px;
  }

  &__msg.is-user &__bubble {
    color: var(--color-palette-ffffff);
    background: var(--el-color-primary);
  }

  &__msg.is-assistant &__bubble {
    color: var(--el-text-color-primary);
    background: var(--el-fill-color-light);
  }

  &__bubble--pending {
    color: var(--el-text-color-secondary);
    background: var(--el-fill-color-light);
  }

  /* ============ 工具步骤 ============ */
  &__steps {
    margin-bottom: 6px;
  }

  &__steps-toggle {
    display: inline-flex;
    gap: 4px;
    align-items: center;
    padding: 2px 8px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
    cursor: pointer;
    background: var(--el-fill-color-light);
    border: 0;
    border-radius: 10px;

    &:hover {
      color: var(--el-color-primary);
    }
  }

  &__step-list {
    display: flex;
    flex-wrap: wrap;
    gap: 4px 6px;
    margin-top: 6px;
  }

  &__step {
    display: inline-flex;
    gap: 3px;
    align-items: center;
    padding: 1px 8px;
    font-size: 11px;
    line-height: 18px;
    color: var(--el-text-color-secondary);
    background: var(--el-fill-color-light);
    border-radius: 10px;

    em {
      font-style: normal;
      color: var(--el-text-color-placeholder);
    }

    &.is-fail {
      color: var(--el-color-danger);
      background: var(--el-color-danger-light-9);
    }
  }

  /* ============ 引用来源 ============ */
  &__refs {
    width: 100%;
    padding-top: 8px;
    margin-top: 8px;
    border-top: 1px dashed var(--el-border-color-lighter);
  }

  &__refs-title {
    margin-bottom: 6px;
    font-size: 11px;
    color: var(--el-text-color-secondary);
  }

  &__ref {
    display: flex;
    gap: 8px;
    align-items: center;
    font-size: 11px;
    line-height: 1.8;
    color: var(--el-text-color-regular);
  }

  &__ref-idx {
    flex-shrink: 0;
    width: 16px;
    height: 16px;
    font-size: 10px;
    line-height: 16px;
    color: var(--el-color-primary);
    text-align: center;
    background: var(--el-color-primary-light-8);
    border-radius: 4px;
  }

  &__ref-name {
    flex: 1;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__ref-score {
    flex-shrink: 0;
    color: var(--el-text-color-secondary);
  }

  &__cost {
    margin-top: 4px;
    font-size: 11px;
    color: var(--el-text-color-placeholder);
  }

  &__archive {
    display: inline-flex;
    gap: 4px;
    align-items: center;
    margin-top: 4px;
    padding: 1px 8px;
    font-size: 11px;
    color: var(--el-color-success);
    background: var(--el-color-success-light-9);
    border-radius: 10px;
  }

  /* ============ 写操作确认 ============ */
  &__confirm {
    width: 100%;
    margin-top: 6px;
    padding: 8px 10px;
    background: var(--el-color-warning-light-9);
    border: 1px solid var(--el-color-warning-light-5);
    border-radius: 6px;
  }

  &__confirm-head {
    display: flex;
    gap: 6px;
    align-items: flex-start;
    font-size: 12px;
    line-height: 18px;
    color: var(--el-text-color-primary);
    overflow-wrap: anywhere;
  }

  &__confirm-actions {
    display: flex;
    gap: 8px;
    margin-top: 8px;
  }

  /* ============ Markdown ============ */
  &__md {
    width: 100%;
    font-size: 13px;
    line-height: 1.7;
    color: var(--el-text-color-primary);
    overflow-wrap: anywhere;

    :deep(p) {
      margin: 0 0 6px;
    }

    :deep(ul),
    :deep(ol) {
      padding-left: 18px;
      margin: 0 0 6px;
    }

    :deep(li) {
      margin: 0 0 2px;
    }

    :deep(h1),
    :deep(h2),
    :deep(h3),
    :deep(h4) {
      margin: 8px 0 4px;
      font-size: 14px;
      font-weight: 600;
    }

    :deep(code) {
      padding: 0 3px;
      font-size: 12px;
      background: var(--el-fill-color-light);
      border-radius: 3px;
    }

    :deep(pre) {
      padding: 8px;
      margin: 0 0 6px;
      overflow-x: auto;
      font-size: 12px;
      background: var(--el-fill-color-light);
      border-radius: 4px;
    }

    :deep(table) {
      width: 100%;
      font-size: 12px;
      border-collapse: collapse;
    }

    :deep(th),
    :deep(td) {
      padding: 2px 4px;
      border: 1px solid var(--el-border-color-lighter);
    }

    /* 最后一段不留白，否则气泡下方空一块 */
    :deep(> :last-child) {
      margin-bottom: 0;
    }
  }

  /* ============ 窄栏（悬浮面板） ============ */
  &.is-compact {
    .cml__msg {
      margin-bottom: 8px;
    }

    .cml__col {
      max-width: 92%;
    }

    .cml__bubble {
      padding: 8px 12px;
      font-size: 12px;
      line-height: 1.6;
    }

    .cml__md {
      font-size: 12px;
      line-height: 1.6;

      :deep(h1),
      :deep(h2),
      :deep(h3),
      :deep(h4) {
        margin: 6px 0 4px;
        font-size: 12px;
      }

      :deep(code) {
        font-size: 11px;
      }

      :deep(pre) {
        padding: 6px;
        margin: 0 0 6px;
        font-size: 11px;
      }

      :deep(table) {
        font-size: 11px;
      }

      :deep(ul),
      :deep(ol) {
        padding-left: 16px;
      }
    }

    .cml__steps {
      margin-bottom: 4px;
    }

    .cml__step {
      padding: 1px 6px;
      line-height: 16px;
    }
  }
}
</style>
