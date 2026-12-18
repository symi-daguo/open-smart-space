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
  /** 0 = 有效 / 1 = 已撤销 */
  status: number
  remark?: string
  createTime?: number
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
