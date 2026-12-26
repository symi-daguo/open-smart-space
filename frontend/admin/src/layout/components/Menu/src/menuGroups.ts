export interface MenuGroupDef {
  key: string
  title: string
  icon: string
  paths: string[]
}

/**
 * 主导航四分组（仅作用于垂直侧栏；不改动后端菜单表、权限与动态路由）。
 * 路径按顶级菜单前缀匹配，未命中的路由保持原样平铺，不强制归组。
 */
export const MENU_GROUPS: MenuGroupDef[] = [
  {
    key: 'growth',
    title: '经营增长',
    icon: 'ep:trend-charts',
    paths: ['/customer', '/product', '/plan', '/contract', '/fms', '/stats']
  },
  {
    key: 'delivery',
    title: '履约交付',
    icon: 'ep:office-building',
    paths: ['/project', '/purchase', '/stock', '/aftersale']
  },
  {
    key: 'asset',
    title: '资产与知识',
    icon: 'ep:cpu',
    paths: ['/iot', '/kb', '/agent']
  },
  {
    key: 'org',
    title: '组织与系统',
    icon: 'ep:setting',
    paths: ['/org', '/platform', '/system', '/infra', '/edu']
  }
]

function normalizePath(p?: string): string {
  if (!p) return ''
  return p.startsWith('/') ? p : `/${p}`
}

function matches(path: string, prefix: string): boolean {
  return path === prefix || path.startsWith(`${prefix}/`)
}

export function matchGroupDef(route: AppRouteRecordRaw): MenuGroupDef | null {
  const path = normalizePath(route.path)
  if (!path || path === '/') return null
  return MENU_GROUPS.find((g) => g.paths.some((p) => matches(path, p))) ?? null
}

/** 按当前路由路径（含 meta.activeMenu 指向）查所属分组 key；未命中返回 null */
export function findGroupKeyByPath(path?: string): string | null {
  const normalized = normalizePath(path)
  if (!normalized || normalized === '/') return null
  const def = MENU_GROUPS.find((g) => g.paths.some((p) => matches(normalized, p)))
  return def ? def.key : null
}

export interface GroupedRoutes {
  group: MenuGroupDef
  routes: AppRouteRecordRaw[]
}

/** 把顶级路由按分组归并；隐藏路由与未命中分组的路由放入 ungrouped 平铺渲染。 */
export function groupRoutes(routers: AppRouteRecordRaw[]) {
  const visible = routers.filter((v) => !v.meta?.hidden)
  const grouped: GroupedRoutes[] = []
  const ungrouped: AppRouteRecordRaw[] = []
  const byKey = new Map<string, GroupedRoutes>()
  for (const route of visible) {
    const def = matchGroupDef(route)
    if (!def) {
      ungrouped.push(route)
      continue
    }
    let entry = byKey.get(def.key)
    if (!entry) {
      entry = { group: def, routes: [] }
      byKey.set(def.key, entry)
      grouped.push(entry)
    }
    entry.routes.push(route)
  }
  return { grouped, ungrouped }
}
