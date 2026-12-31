/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 方案客户分享
 *
 * <p>文件里有两类接口，<b>调用方式刻意不同</b>：
 * <ul>
 *   <li>管理端（生成/列表/撤销）：走统一的 request 封装，要登录态、要权限</li>
 *   <li>公开端（凭 token 取数据）：走裸 fetch，因为打开链接的是客户，
 *       没有登录态也不该被拉去登录页。用 request 封装会有两个问题：
 *       ① 本地残留过期 token 时它可能触发刷新/跳登录；
 *       ② 业务错误它会弹全局 ElMessage，而客户看到「系统异常」比看到
 *          「链接已过期，请联系设计师」糟得多。</li>
 * </ul>
 */
import request from '@/config/axios'
import type { PlanDesignerVO } from './designer'
import type { PlanDocVO } from './doc'

// ==================== 管理端 ====================

/** 分享活动时间线条目（open / page / dwell / receipt / control） */
export interface PlanShareActivityVO {
  id: string
  shareId: string
  planId: string
  /** open 打开 / page 翻页 / dwell 停留 / receipt 回执 / control 设备操作 */
  type: string
  typeName?: string
  pageNo?: number | null
  dwellMs?: number | null
  detail?: string
  createTime?: number
}

/** 管理端：查询某条分享（或某个方案）的活动时间线 */
export const listPlanShareActivities = async (params: {
  planId?: any
  shareId?: any
  limit?: number
}): Promise<PlanShareActivityVO[]> => {
  return await request.get({ url: '/saas/plan/share/activity/list', params })
}

export interface PlanShareVO {
  id: string
  planId: string
  token: string
  /** 1 = 演示（只播动画） / 2 = 验收（可下真机） */
  mode: number
  allowDevice: boolean
  expireTime?: number | null
  viewCount?: number
  lastViewTime?: number | null
  /** 客户是否已确认方案（分享页提交过「确认方案」回执） */
  confirmed?: boolean
  /** 最近一次确认时间 */
  confirmTime?: number | null
  /** 确认时填写的联系人称呼（可能为空） */
  confirmName?: string
  /** 回执总数（确认 / 有疑问 / 想调整 / 预约沟通） */
  receiptCount?: number
  /** 待处理回执数 */
  pendingReceiptCount?: number
  /** 最近一条回执时间 */
  lastReceiptTime?: number | null
  /** 0 = 有效 / 1 = 已撤销 */
  status: number
  remark?: string
  createTime?: number
}

/** 回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通 */
export type PlanShareReceiptType = 1 | 2 | 3 | 4

export interface PlanShareReceiptVO {
  id: string
  shareId: string
  planId: string
  receiptType: PlanShareReceiptType
  receiptTypeName: string
  content?: string
  contactName?: string
  contactPhone?: string
  /** 0 = 待处理 / 1 = 已处理 */
  status: number
  handleRemark?: string
  handleTime?: number | null
  createTime?: number
}

export interface PlanShareReceiptStatsVO {
  planId?: string | null
  planTotal: number
  sharedPlanTotal: number
  confirmedPlanTotal: number
  /** 方案确认率（%，1 位小数）= 已确认方案数 ÷ 已分享方案数 × 100 */
  confirmRate: number
  shareTotal: number
  confirmedShareTotal: number
  viewTotal: number
  receiptTotal: number
  pendingReceiptTotal: number
  byType: Array<{ receiptType: PlanShareReceiptType; typeName: string; count: number }>
}

/** 生成分享链接 */
export const createPlanShare = async (data: {
  planId: number | string
  mode?: number
  allowDevice?: boolean
  /** 是否向客户展示报价（默认开） */
  allowPrice?: boolean
  expireDays?: number
  remark?: string
}): Promise<PlanShareVO> => {
  return await request.post({ url: '/saas/plan/share/create', data })
}

/** 某方案下的分享记录（含已撤销） */
export const listPlanShares = async (planId: number | string): Promise<PlanShareVO[]> => {
  return await request.get({ url: '/saas/plan/share/list', params: { planId } })
}

/** 撤销分享（链接立刻失效） */
export const revokePlanShare = async (id: number | string): Promise<boolean> => {
  return await request.delete({ url: '/saas/plan/share/revoke', params: { id } })
}

/** 方案下的客户回执列表（新的在前） */
export const listPlanShareReceipts = async (planId: number | string): Promise<PlanShareReceiptVO[]> => {
  return await request.get({ url: '/saas/plan/share/receipt/list', params: { planId } })
}

/** 处理客户回执（标记已处理 + 处理备注） */
export const handlePlanShareReceipt = async (id: number | string, handleRemark?: string): Promise<boolean> => {
  return await request.put({ url: '/saas/plan/share/receipt/handle', data: { id, handleRemark } })
}

/** 方案确认率与回执统计（不传 planId 为当前账号数据范围的全店口径） */
export const getPlanShareReceiptStats = async (planId?: number | string): Promise<PlanShareReceiptStatsVO> => {
  return await request.get({ url: '/saas/plan/share/receipt/stats', params: planId ? { planId } : {} })
}

// ==================== 公开端（免登录） ====================

export interface SharedSceneAction {
  entityId: string
  domain?: string
  service?: string
  data?: Record<string, any>
  delayMs?: number
}

export interface SharedScene {
  id: number | string
  name: string
  category?: string
  description?: string
  actions: SharedSceneAction[]
  matchedActions: number
  totalActions: number
}

export interface SharedPlanVO {
  token: string
  mode: number
  allowDevice: boolean
  /** 是否向客户展示报价（缺省视为展示） */
  allowPrice?: boolean
  expireTime?: string | null
  /** 客户是否已确认本方案（分享页提交过「确认方案」回执） */
  confirmed?: boolean
  /** 最近一次确认时间 */
  confirmTime?: string | null
  /** 方案数据；价格字段已被后端剥离 */
  plan: PlanDesignerVO
  /** HA 实体 → 点位编号 */
  entityItemMap: Record<string, number | string>
  scenes: SharedScene[]
  /**
   * 方案交付册（价格已由后端 getForShare 剥离）
   *
   * <p>客户拿到的是一条 HTML 链接，只有能点的户型图不算「看设计」——
   * 需求、空间、场景、设备、交付说明都在册子里。门店没做过册子时为 null。
   */
  doc?: PlanDocVO | null
}

const publicBase = () => {
  const base = import.meta.env.VITE_BASE_URL || ''
  const api = import.meta.env.VITE_API_URL || '/admin-api'
  return `${base}${api}`
}

/**
 * 凭 token 取分享数据
 *
 * <p>失败时抛出**给人看的话**（后端 msg 已经写成客户能懂的句子），
 * 页面直接展示即可，不要再包一层「请求失败」。
 */
/**
 * 分享页控制设备（免登录，授权靠 URL 里的 token）
 *
 * <p>和看数据走同一个公开前缀，不带头、不带登录态。
 * 客户在自己家里按一下开关，灯就真的动 —— 这是这套演示最有说服力的地方。
 */
export const controlSharedItem = async (
  token: string,
  itemId: string,
  service: string,
  data?: Record<string, any>
): Promise<{ success: boolean; message?: string; visual?: any }> => {
  const resp = await fetch(
    `${publicBase()}/saas/plan/share/public/${encodeURIComponent(token)}/control`,
    {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify({ itemId, service, data: data || {} })
    }
  )
  if (!resp.ok) {
    throw new Error(`网络异常（${resp.status}），请稍后重试`)
  }
  const json = await resp.json()
  if (json.code !== 0) {
    // 后端给的是人话（「这条分享没有开放设备操作」等），原样抛给调用方展示
    throw new Error(json.msg || '操作失败')
  }
  return json.data || { success: true }
}

export interface SharedReceiptSubmitResp {
  id: string
  receiptType: PlanShareReceiptType
  receiptTypeName: string
  createTime: string
  confirmed: boolean
  confirmTime?: string | null
}

/**
 * 客户在分享页提交回执（免登录，授权靠 token）
 *
 * 与 controlSharedItem 一样走裸 fetch：失败时后端返回的是给客户看的人话，原样抛给页面展示。
 */
export const submitSharedReceipt = async (
  token: string,
  data: { receiptType: PlanShareReceiptType; content?: string; contactName?: string; contactPhone?: string }
): Promise<SharedReceiptSubmitResp> => {
  const resp = await fetch(
    `${publicBase()}/saas/plan/share/public/${encodeURIComponent(token)}/receipt`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify(data)
    }
  )
  if (!resp.ok) {
    throw new Error(`网络异常（${resp.status}），请稍后重试`)
  }
  const json = await resp.json()
  if (json.code !== 0) {
    throw new Error(json.msg || '提交失败，请稍后重试')
  }
  return json.data as SharedReceiptSubmitResp
}

/**
 * 公开端上报分享活动（翻页 / 停留时长）
 *
 * 免登录、裸 fetch；失败静默忽略（不打扰客户）。用 keepalive 保证页面关闭瞬间
 * 上报也能发出；只允许 page / dwell 两类，其余类型由后端拒绝。
 */
export const submitShareActivity = async (
  token: string,
  data: { type: 'page' | 'dwell'; pageNo?: number; dwellMs?: number; detail?: string }
): Promise<void> => {
  try {
    await fetch(`${publicBase()}/saas/plan/share/public/${encodeURIComponent(token)}/activity`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify(data),
      keepalive: true
    })
  } catch {
    // 静默失败：活动上报不影响客户主流程
  }
}

export const getSharedPlan = async (token: string): Promise<SharedPlanVO> => {
  const resp = await fetch(`${publicBase()}/saas/plan/share/public/${encodeURIComponent(token)}`, {
    method: 'GET',
    headers: { Accept: 'application/json' }
  })
  if (!resp.ok) {
    throw new Error(`网络异常（${resp.status}），请稍后重试`)
  }
  const body = await resp.json()
  if (body.code !== 0) {
    throw new Error(body.msg || '链接打不开，请联系设计师重新发一份')
  }
  return body.data as SharedPlanVO
}

/**
 * 导出固定静态 PPTX（免登录，凭分享 token）
 *
 * <p>不带 snapshot 时走 GET（沿用后端已缓存的渲染图版式）；
 * 传入当前 3D 实时画面快照（JPEG data URL）时走 POST，后端严格校验后作为第 3 页静态图。
 * 429（生成并发已满）/ 400（快照不合规）会解析后端中文提示并抛出，直接展示给客户即可。
 */
export const exportSharedPptx = async (
  token: string,
  snapshot?: string | null
): Promise<{ blob: Blob; fileName: string }> => {
  const url = `${publicBase()}/saas/plan/share/public/${encodeURIComponent(token)}/pptx`
  const resp = snapshot
    ? await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ snapshot })
      })
    : await fetch(url, { method: 'GET', headers: { Accept: 'application/json' } })
  if (!resp.ok) {
    let msg = ''
    try {
      const json = await resp.json()
      msg = json?.msg || ''
    } catch {
      // 非 JSON 错误体（网关错误页等）走默认提示
    }
    if (!msg) {
      msg =
        resp.status === 429
          ? '演示册正在生成，请 10 秒后重试'
          : resp.status === 400
            ? '3D 快照无法使用，请重试'
            : `导出失败（${resp.status}），请稍后重试`
    }
    throw new Error(msg)
  }
  const blob = await resp.blob()
  let fileName = '方案演示册.pptx'
  const cd = resp.headers.get('Content-Disposition') || ''
  const m = /filename\*=UTF-8''([^;]+)/i.exec(cd)
  if (m && m[1]) {
    try {
      fileName = decodeURIComponent(m[1])
    } catch {
      // 保留默认文件名
    }
  }
  return { blob, fileName }
}
