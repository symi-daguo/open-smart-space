import { getModuleList, type ModuleVO } from '@/api/saas/module'

/**
 * 板块开关的前端侧过滤。
 *
 * 后端已经把关闭板块的接口打成 404，但如果左侧菜单还露着，客户点进去只会看到
 * 一排「系统异常」。所以菜单和路由必须在生成之前就按同一份开关过滤掉。
 *
 * 缓存 30 秒：路由生成、页面刷新、板块管理页保存各取一次，不需要每次导航都打接口。
 * 接口失败时按「全部启用」处理 —— 宁可多显示一个菜单，也不能让整个后台进不去。
 */
const TTL_MS = 30_000

/** 没有独立菜单、但属于某板块的静态页面 */
const EXTRA_ROUTE_MODULE: Record<string, string> = {
  '/screen': 'stats'
}

let cache: { at: number; states: ModuleVO[] } | null = null

export const normalizePath = (path?: string): string => {
  if (!path) return ''
  let value = path.trim()
  if (!value.startsWith('/')) value = `/${value}`
  return value.replace(/\/+$/, '') || '/'
}

export async function getModuleStates(): Promise<ModuleVO[]> {
  if (cache && Date.now() - cache.at < TTL_MS) return cache.states
  try {
    const states = (await getModuleList()) || []
    cache = { at: Date.now(), states }
    return states
  } catch (e) {
    console.warn('[module] 板块开关读取失败，按全部启用处理', e)
    return []
  }
}

/** 已关闭板块对应的前端根路径 */
export async function getDisabledPaths(): Promise<Set<string>> {
  const states = await getModuleStates()
  const disabled = new Set<string>()
  states.forEach((item) => {
    if (!item.enabled && item.path) disabled.add(normalizePath(item.path))
  })
  return disabled
}

/** 当前路径是否落在已关闭板块下 */
export function isRouteDisabled(path: string, disabled: Set<string>): boolean {
  const target = normalizePath(path)
  if (!target) return false
  for (const prefix of disabled) {
    if (target === prefix || target.startsWith(`${prefix}/`)) return true
  }
  const extra = Object.entries(EXTRA_ROUTE_MODULE).find(
    ([route]) => target === route || target.startsWith(`${route}/`)
  )
  if (extra) {
    const states = cache?.states || []
    const state = states.find((item) => item.code === extra[1])
    return state ? !state.enabled : false
  }
  return false
}

export function invalidateModuleCache(): void {
  cache = null
}