import { getRouteTitle } from '@/utils/routeTitle'
import { isUrl } from '@/utils/is'
import { pathResolve } from '@/utils/routerHelper'

export interface PageCandidate {
  title: string
  path: string
  icon?: string
}

/**
 * 把当前用户可访问的菜单路由拍平成叶子页面候选；
 * 隐藏路由、纯目录不出现在命令面板里。
 */
export function flattenAccessiblePages(
  routes: AppRouteRecordRaw[],
  parentPath = ''
): PageCandidate[] {
  const out: PageCandidate[] = []
  for (const route of routes) {
    if (route.meta?.hidden) continue
    const fullPath = isUrl(route.path) ? route.path : pathResolve(parentPath, route.path)
    const children = (route.children ?? []).filter((child) => !child.meta?.hidden)
    if (children.length === 0) {
      out.push({ title: getRouteTitle(route.meta), path: fullPath, icon: route.meta?.icon })
      continue
    }
    // 顶级单生子节点（path 为空）：落地到父路径
    const onlyBlankChild = children.length === 1 && !children[0].path
    if (onlyBlankChild) {
      out.push({ title: getRouteTitle(route.meta), path: fullPath, icon: route.meta?.icon })
      continue
    }
    out.push(...flattenAccessiblePages(children, fullPath))
  }
  return out
}

/** 标题或路径包含关键词（忽略大小写）即命中 */
export function matchPageCandidate(candidate: PageCandidate, keyword: string): boolean {
  const kw = keyword.trim().toLowerCase()
  if (!kw) return true
  return (
    candidate.title.toLowerCase().includes(kw) ||
    candidate.path.toLowerCase().includes(kw)
  )
}
