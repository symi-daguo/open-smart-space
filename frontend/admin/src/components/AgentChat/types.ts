/**
 * 对话消息的前端模型
 *
 * 为什么单独一层：接口里 assistant 的工具过程叫 toolSteps、引用叫 refs，
 * 而悬浮面板（AgentPanel）一直用的是 steps / pending。两边字段名不一致，
 * 如果直接把接口对象塞进渲染组件，就要在模板里到处写兼容分支。
 * 统一映射成 ChatMsg 后，渲染组件只认一种形状。
 */
import type {
  AgentChatMessageVO,
  AgentGuideVO,
  AgentPendingVO,
  AgentStepVO,
  ChatRefVO
} from '@/api/saas/agent/chat'

/** 接口里的 role 是数字：1 = 用户 / 2 = 助手 */
export const CHAT_ROLE = { user: 1, assistant: 2 } as const

export interface ChatMsg {
  role: 'user' | 'assistant'
  content: string
  /** 未配置模型时后端返回的配置引导 */
  guide?: AgentGuideVO
  /** 这轮调用了哪些工具 */
  steps?: AgentStepVO[]
  /** 等待用户点确认的写操作 */
  pending?: AgentPendingVO[]
  /** 引用来源（知识问答） */
  refs?: ChatRefVO[]
  /** 回答耗时 */
  costMs?: number
  /** 本轮问答已归档到客户/项目 */
  archived?: boolean
}

/** 接口消息 → 渲染消息 */
export const mapApiMessage = (m: AgentChatMessageVO): ChatMsg => ({
  role: m.role === CHAT_ROLE.assistant ? 'assistant' : 'user',
  content: m.content || '',
  steps: m.toolSteps?.length ? m.toolSteps : undefined,
  refs: m.refs?.length ? m.refs : undefined,
  costMs: m.costMs
})

/** 引用来源的显示名：内置引擎给 knowledgeTitle，外部 WeKnora 给 title */
export const refName = (r: ChatRefVO): string => r.knowledgeTitle || r.title || '未命名文档'
