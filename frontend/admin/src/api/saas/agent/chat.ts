/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface AgentGuideVO {
  title: string
  intro: string
  steps: string[]
  sqlExample?: string
  defaultScopes: string[]
  denied: string[]
  howToAdjust?: string
  riskNote?: string
}

export interface AgentStatusVO {
  available: boolean
  /** 配置字段是否齐全（齐全 ≠ 连得上） */
  configured?: boolean
  /** 真的打了模型服务一次，能通才为 true */
  reachable?: boolean
  model?: string
  reason?: string
  hint?: string
  /** 未配置时的结构化引导（配置步骤 + 默认可读范围 + 禁止项 + 调整方法） */
  guide?: AgentGuideVO
}

/** 一次工具调用：界面用来显示「查了库存 / 查了客户」这类过程 */
export interface AgentStepVO {
  tool: string
  label: string
  ok: boolean
  note?: string
}

/**
 * 等待确认的动作
 *
 * 写操作（控制设备 / 下发场景 / 登记收支）不会自动执行，先挂在这里等用户点确认。
 * args 是模型当时给的那一份，确认时**原样回传**——不让模型再生成一次，避免「确认的是张三执行的是李四」。
 */
export interface AgentPendingVO {
  callId?: string
  toolName: string
  label: string
  args?: Record<string, any>
  summary?: string
}

export interface AgentChatResultVO {
  ok: boolean
  answer?: string
  message?: string
  model?: string
  contextChars?: number
  /** 本轮调用过的工具 */
  steps?: AgentStepVO[]
  /** 待用户确认的写操作 */
  pending?: AgentPendingVO[]
  /** 未配置模型时后端返回引导，前端渲染成卡片而不是一句干巴巴的失败提示 */
  guide?: AgentGuideVO
  /** 本轮所属会话 id：首次提问时后端创建并回传，后续提问带上它才能续到同一会话 */
  sessionId?: string | number
  /** 会话标题（后端按首问生成的摘要，可能为空） */
  sessionTitle?: string
  /** 本轮问答是否已归档到客户/项目 */
  archived?: boolean
  /** 归档记录编号 */
  archiveId?: string | number
}

export interface AgentMessage {
  role: 'user' | 'assistant'
  content: string
}

/** 会话来源：1 = 经营助手（工作台悬浮窗/独立对话页），2 = 知识问答 */
export const CHAT_SOURCE = {
  AGENT: 1,
  KB: 2
} as const

/** 会话 */
export interface AgentChatSessionVO {
  id: string | number
  /** 1 = 经营助手 / 2 = 知识问答 */
  source: number
  title?: string
  /** 最后一条消息时间 */
  lastTime?: string
  msgCount?: number
  /** 最后一条消息的截断摘要 */
  preview?: string
  /** 归档目标客户（可能为空） */
  customerId?: string | number
  /** 归档目标项目（可能为空） */
  projectId?: string | number
  deptId?: string | number
  customerName?: string
  projectName?: string
}

/** 历史消息里的引用来源（知识问答用，结构同 BrandKbAnswerVO.references） */
export interface ChatRefVO {
  title?: string
  content?: string
  knowledgeTitle?: string
  score?: number
  headingPath?: string
}

/**
 * 一条历史消息
 *
 * 注意 role 是数字：1 = 用户 / 2 = 助手。
 * 工具过程字段叫 toolSteps（对话接口返回的叫 steps），别再记混。
 */
export interface AgentChatMessageVO {
  id?: string | number
  sessionId?: string | number
  /** 1 = 用户 / 2 = 助手 */
  role: number
  content: string
  toolSteps?: AgentStepVO[]
  refs?: ChatRefVO[]
  costMs?: number
  createTime?: string
}

/** 日历上某一天的对话条数 */
export interface ChatCalendarItemVO {
  /** yyyy-MM-dd */
  date: string
  count: number
}

/**
 * 助手是否可用
 *
 * 未配置模型时后端返回 available=false + 原因，前端据此直接显示提示，
 * 不去发一个必然失败的对话请求。
 */
export const getAgentStatus = async (): Promise<AgentStatusVO> => {
  return await request.get({ url: '/saas/agent/chat/status' })
}

/**
 * 对话（只读问答）
 *
 * 后端会把当前经营看板数据注入 system prompt，所以这里不用传业务参数。
 */
export const chatWithAgent = async (data: {
  message: string
  history?: AgentMessage[]
  /** 续会话：首次提问不传，后端创建后回传，之后每次都要带 */
  sessionId?: string | number
  /** 归档目标客户（可选）：带上后本轮问答可归档到该客户 */
  customerId?: string | number
  /** 归档目标项目（可选）：带上后本轮问答可归档到该项目 */
  projectId?: string | number
}): Promise<AgentChatResultVO> => {
  return await request.post({ url: '/saas/agent/chat', data })
}

/**
 * 会话分页
 *
 * 后端暂不支持 keyword，搜索由前端在已拉到的列表上过滤。
 */
export const getChatSessionPage = (params: {
  pageNo: number
  pageSize: number
  /** 1 = 经营助手 / 2 = 知识问答 */
  source?: number
  /** yyyy-MM-dd，只看某天 */
  date?: string
  customerId?: string | number
  projectId?: string | number
}): Promise<PageResult<AgentChatSessionVO[]>> => {
  return request.get({ url: '/saas/agent/chat/session/page', params })
}

/** 某个会话的全部消息（按时间正序） */
export const getChatSessionMessages = (sessionId: string | number): Promise<AgentChatMessageVO[]> =>
  request.get({ url: '/saas/agent/chat/session/messages', params: { sessionId } })

/** 某个月每天有几条对话，用于日历角标 */
export const getChatCalendar = (month: string): Promise<ChatCalendarItemVO[]> =>
  request.get({ url: '/saas/agent/chat/calendar', params: { month } })

/** 删除会话（连带删除其消息） */
export const deleteChatSession = (id: string | number): Promise<boolean> =>
  request.delete({ url: '/saas/agent/chat/session/delete', params: { id } })

/**
 * 执行用户已确认的写操作
 *
 * 为什么单独一个接口而不是在对话里带个 confirmed 参数：
 * 确认必须是显式的一次点击。做成参数的话，模型下一轮自己写 confirmed=true 就等于自批自准。
 */
export const executeAgentTool = async (data: {
  toolName: string
  args?: Record<string, any>
}): Promise<{ ok: boolean; answer?: string; message?: string; data?: any }> => {
  return await request.post({ url: '/saas/agent/chat/tool/execute', data })
}
