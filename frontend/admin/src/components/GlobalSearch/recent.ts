/**
 * 全局搜索「最近访问」本地持久化
 *
 * 隐私与合规约束：
 * - 只存 type / title / route 三个字段，禁止存 subtitle、手机号或任何客户联系方式；
 * - 实体标题沿用后端搜索返回的脱敏展示文本，前端不再拼接敏感信息；
 * - 固定 localStorage key，刷新后仍在，最多保留 5 条，按 route 去重、最新在前。
 */

export const RECENT_SEARCH_KEY = 'symi.global-search.recent'

export interface RecentVisit {
  /** page: permissionStore 可达菜单页面；entity: 后端搜索返回的实体 */
  type: 'page' | 'entity'
  /** 展示标题（脱敏文本） */
  title: string
  /** 前端可直达路由（含 query） */
  route: string
}

const MAX_RECENT = 5

const isRecentItem = (value: unknown): value is RecentVisit => {
  if (typeof value !== 'object' || value === null) return false
  const v = value as Record<string, unknown>
  return (
    (v.type === 'page' || v.type === 'entity') &&
    typeof v.title === 'string' &&
    v.title.trim() !== '' &&
    typeof v.route === 'string' &&
    v.route.trim() !== ''
  )
}

/** 读取最近访问；数据损坏 / 非数组时按空处理，不抛错打断搜索 */
export function loadRecentVisits(): RecentVisit[] {
  try {
    const raw = localStorage.getItem(RECENT_SEARCH_KEY)
    if (!raw) return []
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed.filter(isRecentItem).slice(0, MAX_RECENT)
  } catch {
    return []
  }
}

/** 写入最近访问：同 route 去重、最新在前、截断 5 条 */
export function pushRecentVisit(item: RecentVisit): void {
  const list = loadRecentVisits().filter((r) => r.route !== item.route)
  list.unshift({ type: item.type, title: item.title, route: item.route })
  const next = list.slice(0, MAX_RECENT)
  try {
    localStorage.setItem(RECENT_SEARCH_KEY, JSON.stringify(next))
  } catch {
    // 存储被禁用 / 配额满时不影响搜索主流程
  }
}

/** 清空最近访问并移除本地缓存 */
export function clearRecentVisits(): void {
  try {
    localStorage.removeItem(RECENT_SEARCH_KEY)
  } catch {
    // ignore
  }
}
