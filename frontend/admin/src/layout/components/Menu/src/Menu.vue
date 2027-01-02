<script lang="tsx">
import { PALETTE } from '@/styles/palette'
import { PropType, nextTick, onBeforeUnmount, onMounted } from 'vue'
import { ElMenu, ElScrollbar } from 'element-plus'
import type { MenuInstance } from 'element-plus'
import { Icon } from '@/components/Icon'
import { useAppStore } from '@/store/modules/app'
import { usePermissionStore } from '@/store/modules/permission'
import { useRenderMenuItem } from './components/useRenderMenuItem'
import { groupRoutes, findGroupKeyByPath } from './menuGroups'
import { hasOneShowingChild } from './helper'
import { isUrl } from '@/utils/is'
import { useDesign } from '@/hooks/web/useDesign'
import { createRouteLocation, resolveDynamicPath } from '@/utils/routeParams'
import { isHeaderNavLayout, isHorizontalMenuLayout, isTwoColumnLayout } from '@/utils/layout'
import { cloneDeep } from 'lodash-es'
import { pathResolve } from '@/utils/routerHelper'
import { getRouteTitle } from '@/utils/routeTitle'
import {
  findRouteByPath,
  getRootMenuActivePath,
  getRootMenuRoute,
  normalizeMenuTargetPath
} from './menuRoute'

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('menu')

export default defineComponent({
  name: 'Menu',
  props: {
    mode: {
      type: String as PropType<'horizontal' | 'vertical'>,
      default: undefined
    },
    menuSelect: {
      type: Function as PropType<(index: string) => void>,
      default: undefined
    },
    rootOnly: {
      type: Boolean,
      default: false
    },
    theme: {
      type: String as PropType<'header' | 'menu'>,
      default: 'menu'
    },
    split: {
      type: Boolean,
      default: false
    },
    menus: {
      type: Array as PropType<AppRouteRecordRaw[]>,
      default: undefined
    },
    // 二级菜单标题：未传时，split（mixed-nav 左侧）取当前一级菜单标题，其它为空不显示
    secondaryTitle: {
      type: String,
      default: undefined
    }
  },
  setup(props) {
    const { t } = useI18n()

    const appStore = useAppStore()

    const layout = computed(() => appStore.getLayout)

    const { push, currentRoute, resolve } = useRouter()

    const permissionStore = usePermissionStore()

    const menuWrapRef = ref<HTMLElement>()

    const menuRef = ref<MenuInstance>()

    const menuMode = computed(
      (): 'vertical' | 'horizontal' =>
        props.mode || (isHorizontalMenuLayout(unref(layout)) ? 'horizontal' : 'vertical')
    )

    const collapse = computed(() => appStore.getCollapse)

    // 导航分组折叠态持久化（localStorage），刷新后恢复；只在垂直侧栏启用分组
    const GROUP_COLLAPSE_KEY = 'symi.menu.group-collapsed'
    const readGroupCollapsed = (): Record<string, boolean> => {
      try {
        return JSON.parse(localStorage.getItem(GROUP_COLLAPSE_KEY) || '{}')
      } catch {
        return {}
      }
    }
    const groupCollapsed = ref<Record<string, boolean>>(readGroupCollapsed())
    // 手动折叠抑制表（仅本次会话内存）：groupKey -> 触发手动折叠时所在路由 path。
    // 留在同一路由时自动展开不得把刚被用户收起的组重新弹开；切到其他路由后清除。
    const suppressedGroupPaths = ref<Record<string, string>>({})
    const persistGroupCollapsed = () => {
      try {
        localStorage.setItem(GROUP_COLLAPSE_KEY, JSON.stringify(groupCollapsed.value))
      } catch {
        // 隐私模式 / 存储满时静默降级：本次会话内仍可折叠
      }
    }
    const toggleGroup = (key: string) => {
      const nextCollapsed = !groupCollapsed.value[key]
      groupCollapsed.value = { ...groupCollapsed.value, [key]: nextCollapsed }
      persistGroupCollapsed()
      if (nextCollapsed) {
        // 手动折叠：记下当前路由，同一路由不再被自动展开弹开
        const activePath = unref(activeMenu)
        suppressedGroupPaths.value = { ...suppressedGroupPaths.value, [key]: activePath }
      } else {
        // 手动展开：清除该组的抑制记录
        const { [key]: _omit, ...rest } = suppressedGroupPaths.value
        suppressedGroupPaths.value = rest
      }
    }

    const uniqueOpened = computed(() => appStore.getUniqueOpened)

    const horizontalOverflowOpened = ref(false)

    const horizontalOverflowStyle = ref<Record<string, string>>({})

    const horizontalOverflowRoutes = ref<AppRouteRecordRaw[]>([])

    const getRootOnlyMenuRoute = (route: AppRouteRecordRaw): AppRouteRecordRaw => {
      const firstVisibleChild = route.children?.find((child) => !child.meta?.hidden)
      const meta =
        route.meta?.title || !firstVisibleChild
          ? route.meta
          : {
              ...route.meta,
              icon: firstVisibleChild.meta?.icon,
              title: firstVisibleChild.meta?.title,
              // 标题来源随标题一起复制，后端菜单原文不被当作语言 key 翻译
              titleSource: firstVisibleChild.meta?.titleSource
            }
      return {
        ...route,
        children: undefined,
        meta
      }
    }

    const routers = computed(() => {
      const sourceRouters =
        props.menus ||
        (props.split ? permissionStore.getMenuTabRouters : permissionStore.getRouters)
      if (!props.rootOnly) {
        return sourceRouters
      }
      return sourceRouters.map(getRootOnlyMenuRoute)
    })

    // 仅垂直侧栏（非 rootOnly / 非 split 双栏）启用四分组；其余布局沿用原菜单渲染
    const groupedMenu = computed(() => {
      if (unref(menuMode) !== 'vertical' || props.rootOnly || props.split) {
        return null
      }
      return groupRoutes(unref(routers))
    })

    // 二级菜单标题：标题来源与顶栏一级菜单一致（含首个可见子项回退、后端原文）
    const secondaryTitle = computed(() => {
      if (props.secondaryTitle !== undefined) {
        return props.secondaryTitle
      }
      if (!props.split) {
        return ''
      }
      const path = (unref(currentRoute).meta.activeMenu as string) || unref(currentRoute).path
      const rootRoute = getRootMenuRoute(permissionStore.getRouters, path)?.route
      return rootRoute ? getRouteTitle(getRootOnlyMenuRoute(rootRoute).meta) : ''
    })

    // 仅垂直且未折叠时显示（双栏布局的扩展菜单不折叠，与 ElMenu 的 collapse 规则一致）
    const showSecondaryTitle = computed(
      () =>
        !!unref(secondaryTitle) &&
        unref(menuMode) === 'vertical' &&
        (isTwoColumnLayout(unref(layout)) || !unref(collapse))
    )

    const activeMenu = computed(() => {
      const { meta, path } = unref(currentRoute)
      const currentPath = (meta.activeMenu as string) || path
      if (props.rootOnly) {
        return (
          permissionStore.getMenuRootPath ||
          getRootMenuActivePath(permissionStore.getRouters, currentPath)
        )
      }
      // if set path, the sidebar will highlight the path you set
      if (meta.activeMenu) {
        return normalizeMenuTargetPath(meta.activeMenu as string)
      }
      return path
    })

    // 品牌配色：el-menu 的 background-color/text-color 是 prop，
    // 传 CSS 变量字符串时组件内部无法解析（会回退成默认深色），
    // 所以这里给实际色值 —— 但必须从 var.css 实时读，不能写死。
    //
    // 写死过一次的教训：这里原本是 'palette-ffffff' 字面量，
    // 切深色主题后侧边栏还是白底，菜单文字跟着主题变成浅色，浅字压白底；
    // 侧边栏底部没有菜单项的那一段更是直接露出一整块白。
    // CSS 变量在 .dark 下已经改过，但 computed 不会自己重算，
    // 所以下面每个 computed 里都显式 void 一下 getIsDark 建立依赖。
    const readCssVar = (name: string, fallback: string) => {
      if (typeof window === 'undefined') return fallback
      const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim()
      return value || fallback
    }

    // 主题色变化后需要重新读取 CSS 变量；readCssVar 本身不是响应式的，
    // 因此显式读取 theme 中与菜单相关的字段，建立响应式依赖，保证选色即时生效。
    const trackMenuTheme = () => {
      void appStore.getTheme.leftMenuBgColor
      void appStore.getTheme.leftMenuBgLightColor
      void appStore.getTheme.leftMenuBgActiveColor
      void appStore.getTheme.leftMenuTextColor
      void appStore.getTheme.leftMenuTextActiveColor
    }

    const menuBgColor = computed(() => {
      void appStore.getIsDark
      trackMenuTheme()
      return props.theme === 'header' ? PALETTE['1c1b2e'] : readCssVar('--left-menu-bg-color', PALETTE['ffffff'])
    })

    const menuTextColor = computed(() => {
      void appStore.getIsDark
      trackMenuTheme()
      return props.theme === 'header' ? PALETTE['e6ebf5'] : readCssVar('--left-menu-text-color', PALETTE['4a4a5c'])
    })

    const menuActiveTextColor = computed(() => {
      void appStore.getIsDark
      trackMenuTheme()
      return props.theme === 'header'
        ? 'var(--top-header-text-color)'
        : readCssVar('--left-menu-text-active-color', PALETTE['2157ac'])
    })

    const getFirstChildPath = (
      route: AppRouteRecordRaw,
      parentPath: string
    ): string | undefined => {
      const firstChild = route.children?.find((child) => !child.meta?.hidden)
      if (!firstChild) {
        return undefined
      }
      const childPath = pathResolve(parentPath, firstChild.path)
      if (firstChild.redirect) {
        return firstChild.redirect as string
      }
      if (firstChild.children?.length) {
        return getFirstChildPath(firstChild, childPath) || childPath
      }
      return childPath
    }

    const isSubMenuRoute = (route: AppRouteRecordRaw) => {
      const children = route.children || []
      const { oneShowingChild, onlyOneChild } = hasOneShowingChild(children, route)
      return (
        !!children.length &&
        !(
          oneShowingChild &&
          (!onlyOneChild?.children || onlyOneChild?.noShowingChildren) &&
          !route.meta?.alwaysShow
        )
      )
    }

    const findOpenMenuPaths = (
      routes: AppRouteRecordRaw[],
      targetPath: string,
      parentPath = '/',
      parents: string[] = []
    ): string[] => {
      for (const route of routes) {
        if (route.meta?.hidden) {
          continue
        }
        const fullPath = isUrl(route.path) ? route.path : pathResolve(parentPath, route.path)
        const resolvedFullPath = isUrl(fullPath)
          ? fullPath
          : resolveDynamicPath(fullPath, route.meta?.params as Record<string, any>)
        const nextParents = isSubMenuRoute(route) ? [...parents, resolvedFullPath] : parents
        const matchedSelf = fullPath === targetPath || resolvedFullPath === targetPath
        const matchedChild = route.children?.length
          ? findOpenMenuPaths(route.children, targetPath, fullPath, nextParents)
          : []

        if (matchedChild.length) {
          return matchedChild
        }
        if (
          matchedSelf ||
          (!isUrl(resolvedFullPath) &&
            resolvedFullPath !== '/' &&
            targetPath.startsWith(`${resolvedFullPath}/`))
        ) {
          return nextParents
        }
      }
      return []
    }

    const defaultOpeneds = computed(() => {
      if (unref(menuMode) === 'horizontal') {
        return []
      }
      if (props.rootOnly) {
        return []
      }
      /*
       * 折叠态（手机上侧栏收成图标条）不要默认展开任何子菜单。
       *
       * Element Plus 在 collapse 模式下会把「已打开的子菜单」渲染成一个浮层，
       * 而这里的返回值带着当前路由的父级菜单 —— 结果页面一打开就有一块
       * 202×536 的浮层常驻盖住内容区（实测在 (54,284)），按 Esc、鼠标移出都不消失，
       * 因为它不是 hover 残留，而是 open 状态。折叠态下等用户点图标再展开即可。
       */
      if (unref(collapse)) {
        return []
      }
      return findOpenMenuPaths(unref(routers), normalizeMenuTargetPath(unref(activeMenu)))
    })

    let lastAutoOpeneds: string[] = []

    const warnMenuOpenError = (action: 'close' | 'open', path: string, error: unknown) => {
      if (!import.meta.env.DEV) {
        return
      }
      console.warn(`[Menu] Failed to ${action} submenu "${path}"`, error)
    }

    const setSplitMenus = (targetPath: string) => {
      const rootInfo = getRootMenuRoute(permissionStore.getRouters, targetPath)
      const rootPath =
        rootInfo?.fullPath || getRootMenuActivePath(permissionStore.getRouters, targetPath)
      const rootRoute = rootInfo?.route
      const children = rootRoute?.children?.length
        ? cloneDeep(rootRoute.children).map((child) => {
            child.path = pathResolve(rootPath, child.path)
            return child
          })
        : []
      permissionStore.setMenuRootPath(rootPath)
      permissionStore.setMenuTabRouters(children)
    }

    watch(
      () =>
        [
          (unref(currentRoute).meta.activeMenu as string) || unref(currentRoute).path,
          permissionStore.getRouters,
          props.rootOnly,
          props.split
        ] as const,
      ([path, _routers, rootOnly, split]) => {
        if (split) {
          setSplitMenus(path)
        } else if (rootOnly) {
          permissionStore.setMenuRootPath(getRootMenuActivePath(permissionStore.getRouters, path))
        }
      },
      {
        immediate: true
      }
    )

    const syncDefaultOpeneds = () => {
      if (unref(menuMode) === 'horizontal' || props.rootOnly) {
        lastAutoOpeneds = []
        return
      }
      nextTick(() => {
        const menu = unref(menuRef)
        if (!menu) {
          return
        }
        const nextOpeneds = unref(defaultOpeneds)
        if (unref(uniqueOpened)) {
          lastAutoOpeneds
            .filter((path) => !nextOpeneds.includes(path))
            .forEach((path) => {
              try {
                menu.close(path)
              } catch (error) {
                warnMenuOpenError('close', path, error)
              }
            })
        }
        nextOpeneds.forEach((path) => {
          try {
            menu.open(path)
          } catch (error) {
            warnMenuOpenError('open', path, error)
          }
        })
        lastAutoOpeneds = [...nextOpeneds]
      })
    }

    watch(
      () =>
        [
          unref(menuMode),
          unref(collapse),
          unref(defaultOpeneds).join(','),
          unref(uniqueOpened)
        ] as const,
      syncDefaultOpeneds,
      {
        flush: 'post',
        immediate: true
      }
    )

    // 进入某分组路由时自动展开对应分组；用户手动折叠过的同一路由不再反弹弹开
    const autoExpandGroup = (path: string) => {
      if (unref(menuMode) !== 'vertical' || props.rootOnly || props.split || unref(collapse)) {
        return
      }
      // 路由变化时清除其他路由的抑制记录，保证稍后重新进入该分组会再次自动展开
      const prunedSuppressed = Object.fromEntries(
        Object.entries(suppressedGroupPaths.value).filter(
          ([, suppressedPath]) => suppressedPath === path
        )
      )
      if (Object.keys(prunedSuppressed).length !== Object.keys(suppressedGroupPaths.value).length) {
        suppressedGroupPaths.value = prunedSuppressed
      }
      const groupKey = findGroupKeyByPath(path)
      if (!groupKey) {
        return
      }
      // 同一路由被用户手动收起：抑制自动展开
      if (suppressedGroupPaths.value[groupKey] === path) {
        return
      }
      if (!groupCollapsed.value[groupKey]) {
        return
      }
      groupCollapsed.value = { ...groupCollapsed.value, [groupKey]: false }
      persistGroupCollapsed()
      const { [groupKey]: _omit, ...rest } = suppressedGroupPaths.value
      suppressedGroupPaths.value = rest
    }

    watch(
      () => [unref(activeMenu), unref(routers), props.rootOnly, props.split] as const,
      ([path]) => autoExpandGroup(path),
      {
        flush: 'post',
        immediate: true
      }
    )

    const scrollActiveHorizontalMenuIntoView = () => {
      if (unref(menuMode) !== 'horizontal') {
        return
      }
      nextTick(() => {
        const wrapper = unref(menuWrapRef)
        const activeItem = wrapper?.querySelector<HTMLElement>(
          '.el-menu--horizontal > .el-menu-item.is-active,.el-menu--horizontal > .el-sub-menu.is-active'
        )
        if (!wrapper || !activeItem) {
          return
        }
        const wrapperRect = wrapper.getBoundingClientRect()
        const itemRect = activeItem.getBoundingClientRect()
        if (itemRect.left < wrapperRect.left) {
          wrapper.scrollLeft -= wrapperRect.left - itemRect.left
        } else if (itemRect.right > wrapperRect.right) {
          wrapper.scrollLeft += itemRect.right - wrapperRect.right
        }
      })
    }

    watch(
      () => [unref(activeMenu), unref(menuMode), unref(routers)] as const,
      scrollActiveHorizontalMenuIntoView,
      {
        flush: 'post',
        immediate: true
      }
    )

    const openHorizontalOverflowMenu = (event: Event) => {
      if (unref(menuMode) !== 'horizontal') {
        return
      }
      const target = event.target as HTMLElement | null
      const trigger = target?.closest<HTMLElement>('.el-sub-menu__hide-arrow')
      if (!trigger) {
        return
      }
      if (event.type === 'click') {
        event.preventDefault()
        event.stopPropagation()
      }
      const rect = trigger.getBoundingClientRect()
      horizontalOverflowRoutes.value = getHorizontalOverflowRoutes()
      horizontalOverflowStyle.value = {
        left: `${rect.left}px`,
        minWidth: '200px',
        position: 'fixed',
        right: 'auto',
        top: `${rect.bottom + 6}px`,
        zIndex: '5000'
      }
      horizontalOverflowOpened.value = true
    }

    // 子菜单标题 / 菜单项可访问性补强：Element Plus 垂直菜单的标题是普通 div，
    // 没有 role / tabindex / aria-expanded，纯键盘无法展开多级菜单。渲染后统一补齐属性、
    // 绑定 Enter/Space（及左右方向键）操作，并用 MutationObserver 同步展开态。
    let a11ySeq = 0
    let a11yPending = false
    let a11yObserver: MutationObserver | undefined
    const syncMenuA11y = () => {
      const wrapper = unref(menuWrapRef)
      if (!wrapper) return
      wrapper.querySelectorAll('.el-sub-menu').forEach((node) => {
        const li = node as HTMLElement
        const title = li.querySelector(':scope > .el-sub-menu__title') as HTMLElement | null
        const list = li.querySelector(':scope > .el-menu--inline') as HTMLElement | null
        if (!title) return
        if (!title.dataset.a11yId) title.dataset.a11yId = `v-menu-submenu-${++a11ySeq}`
        if (!title.hasAttribute('tabindex')) title.setAttribute('tabindex', '0')
        title.setAttribute('role', 'button')
        title.setAttribute('aria-expanded', li.classList.contains('is-opened') ? 'true' : 'false')
        if (list) {
          if (!list.id) list.id = `${title.dataset.a11yId}-list`
          title.setAttribute('aria-controls', list.id)
        }
        if (!title.dataset.a11yBound) {
          title.dataset.a11yBound = '1'
          title.addEventListener('keydown', (event) => {
            if (event.key === 'Enter' || event.key === ' ') {
              event.preventDefault()
              event.stopPropagation()
              title.click()
            } else if (event.key === 'ArrowRight' && !li.classList.contains('is-opened')) {
              event.preventDefault()
              title.click()
            } else if (event.key === 'ArrowLeft' && li.classList.contains('is-opened')) {
              event.preventDefault()
              title.click()
            }
          })
        }
      })
      wrapper.querySelectorAll('.el-menu-item').forEach((node) => {
        const item = node as HTMLElement
        if (item.getAttribute('tabindex') !== '0') item.setAttribute('tabindex', '0')
        if (item.classList.contains('is-active')) item.setAttribute('aria-current', 'page')
        else if (item.hasAttribute('aria-current')) item.removeAttribute('aria-current')
        if (!item.dataset.a11yBound) {
          item.dataset.a11yBound = '1'
          item.addEventListener('keydown', (event) => {
            if (event.key === 'Enter' || event.key === ' ') {
              event.preventDefault()
              event.stopPropagation()
              item.click()
            }
          })
        }
      })
    }
    const scheduleSyncMenuA11y = () => {
      if (a11yPending) return
      a11yPending = true
      queueMicrotask(() => {
        a11yPending = false
        syncMenuA11y()
      })
    }

    onMounted(() => {
      const wrapper = unref(menuWrapRef)
      wrapper?.addEventListener('click', openHorizontalOverflowMenu, true)
      wrapper?.addEventListener('mouseover', openHorizontalOverflowMenu, true)
      nextTick(() => {
        syncMenuA11y()
        const nav = unref(menuWrapRef)
        if (nav && typeof MutationObserver !== 'undefined') {
          a11yObserver = new MutationObserver(scheduleSyncMenuA11y)
          a11yObserver.observe(nav, {
            childList: true,
            subtree: true,
            attributes: true,
            attributeFilter: ['class']
          })
        }
      })
    })

    onBeforeUnmount(() => {
      const wrapper = unref(menuWrapRef)
      wrapper?.removeEventListener('click', openHorizontalOverflowMenu, true)
      wrapper?.removeEventListener('mouseover', openHorizontalOverflowMenu, true)
      a11yObserver?.disconnect()
      a11yObserver = undefined
    })

    const menuSelect = (index: string) => {
      horizontalOverflowOpened.value = false
      if (props.menuSelect) {
        props.menuSelect(index)
      }
      // 移动端抽屉在选定页面后自动收起，避免菜单一直盖住内容区（需再点遮罩才能看到页面）
      const closeMobileDrawer = () => {
        if (appStore.getMobile && !appStore.getCollapse) {
          appStore.setCollapse(true)
        }
      }
      // 自定义事件
      if (isUrl(index)) {
        window.open(index)
        closeMobileDrawer()
      } else {
        const routeInfo = props.rootOnly
          ? getRootMenuRoute(permissionStore.getRouters, index)
          : findRouteByPath(permissionStore.getRouters, index)
        const link = routeInfo?.route.meta?.link
        if (typeof link === 'string') {
          window.open(link)
          closeMobileDrawer()
          return
        }
        const targetPath =
          props.rootOnly && routeInfo?.route.children?.length
            ? (routeInfo.route.redirect as string) ||
              getFirstChildPath(routeInfo.route, routeInfo.fullPath)
            : index

        if (targetPath) {
          const targetRouteInfo = findRouteByPath(permissionStore.getRouters, targetPath)
          const targetLocation = createRouteLocation(
            targetPath,
            targetRouteInfo?.route.meta,
            targetRouteInfo?.route.name
          )
          if (resolve(targetLocation).fullPath === unref(currentRoute).fullPath) {
            closeMobileDrawer()
            return
          }
          push(targetLocation)
          closeMobileDrawer()
        }
      }
    }

    const renderMenuWrap = () => {
      if (isHeaderNavLayout(unref(layout)) || unref(menuMode) === 'horizontal') {
        return renderMenu()
      } else {
        return (
          <ElScrollbar class={{ '!h-[calc(100%-46px)]': unref(showSecondaryTitle) }}>
            {renderMenu()}
          </ElScrollbar>
        )
      }
    }

    const renderMenu = () => {
      return (
        <ElMenu
          ref={menuRef}
          defaultActive={unref(activeMenu)}
          defaultOpeneds={unref(defaultOpeneds)}
          mode={unref(menuMode)}
          menuTrigger={props.rootOnly && unref(menuMode) === 'horizontal' ? 'click' : 'hover'}
          collapse={
            unref(menuMode) === 'horizontal' || isTwoColumnLayout(unref(layout))
              ? false
              : unref(collapse)
          }
          uniqueOpened={unref(menuMode) === 'horizontal' ? false : unref(uniqueOpened)}
          backgroundColor={unref(menuBgColor)}
          ellipsis={unref(menuMode) === 'horizontal' ? true : undefined}
          textColor={unref(menuTextColor)}
          activeTextColor={unref(menuActiveTextColor)}
          popperClass={
            unref(menuMode) === 'vertical'
              ? `${prefixCls}-popper--vertical ${prefixCls}-popper--${props.theme}`
              : `${prefixCls}-popper--horizontal ${prefixCls}-popper--${props.theme}`
          }
          onSelect={menuSelect}
        >
          {{
            default: () => {
              const { renderMenuItem } = useRenderMenuItem()
              const grouped = unref(groupedMenu)
              if (!grouped) {
                return renderMenuItem(unref(routers))
              }
              const nodes: any[] = []
              // 侧栏整体折叠时不渲染分组标题，保持图标平铺（子菜单 hover 弹出由 ElMenu 负责）
              const sidebarCollapsed = unref(collapse)
              // 未归组路由（首页）固定置顶渲染，不再落到四个分组之后
              if (grouped.ungrouped.length) {
                nodes.push(renderMenuItem(grouped.ungrouped))
              }
              grouped.grouped.forEach(({ group, routes }) => {
                if (sidebarCollapsed) {
                  nodes.push(renderMenuItem(routes))
                  return
                }
                const isCollapsed = !!groupCollapsed.value[group.key]
                const groupListId = `v-menu-group-list-${group.key}`
                nodes.push(
                  <li class="el-menu-item-group v-menu-group">
                    <div class="el-menu-item-group__title">
                      <button
                        type="button"
                        class="v-menu-group__title"
                        aria-expanded={!isCollapsed}
                        aria-controls={groupListId}
                        onClick={() => toggleGroup(group.key)}
                      >
                        <span class="v-menu-group__label">{group.title}</span>
                        <Icon
                          icon={isCollapsed ? 'ep:arrow-down' : 'ep:arrow-up'}
                          class="v-menu-group__arrow"
                        />
                      </button>
                    </div>
                    <ul id={groupListId} class="v-menu-group__list">
                      {isCollapsed ? null : renderMenuItem(routes)}
                    </ul>
                  </li>
                )
              })
              return nodes
            }
          }}
        </ElMenu>
      )
    }

    const getOverflowMenuIndex = (route: AppRouteRecordRaw): string => {
      const fullPath = isUrl(route.path) ? route.path : pathResolve('/', route.path)
      return isUrl(fullPath)
        ? fullPath
        : resolveDynamicPath(fullPath, route.meta?.params as Record<string, any>)
    }

    const isVisibleElement = (element: HTMLElement) => {
      const rect = element.getBoundingClientRect()
      const style = window.getComputedStyle(element)
      return (
        rect.width > 0 &&
        rect.height > 0 &&
        style.display !== 'none' &&
        style.visibility !== 'hidden'
      )
    }

    const getVisibleHorizontalRootCount = () => {
      const menu = unref(menuWrapRef)?.querySelector<HTMLElement>('.el-menu--horizontal')
      if (!menu) {
        return 0
      }
      return Array.from(menu.children).filter((item) => {
        const element = item as HTMLElement
        return (
          element.matches('.el-menu-item,.el-sub-menu') &&
          !element.classList.contains('el-sub-menu__hide-arrow') &&
          isVisibleElement(element)
        )
      }).length
    }

    const getHorizontalOverflowRoutes = () => {
      const visibleRoutes = unref(routers).filter((route) => !route.meta?.hidden)
      const menu = unref(menuWrapRef)?.querySelector<HTMLElement>('.el-menu--horizontal')
      const moreMenu = menu?.querySelector(':scope > .el-sub-menu.el-sub-menu__hide-arrow')
      if (!moreMenu) {
        return []
      }
      const visibleRootCount = getVisibleHorizontalRootCount()
      return visibleRoutes.slice(Math.min(visibleRootCount, visibleRoutes.length))
    }

    const renderHorizontalOverflowFallback = () => {
      if (!props.rootOnly || unref(menuMode) !== 'horizontal') {
        return undefined
      }
      const overflowRoutes = unref(horizontalOverflowRoutes)
      if (!overflowRoutes.length) {
        return undefined
      }
      return (
        <div
          class={[
            'el-popper is-pure is-light el-tooltip',
            `${prefixCls}-overflow-fallback`,
            {
              'is-open': unref(horizontalOverflowOpened)
            },
            `${prefixCls}-popper--horizontal`,
            `${prefixCls}-popper--${props.theme}`
          ]}
          style={unref(horizontalOverflowStyle)}
          onMouseleave={() => {
            horizontalOverflowOpened.value = false
          }}
        >
          <ul class="el-menu el-menu--popup">
            {overflowRoutes.map((route) => (
              <li
                key={getOverflowMenuIndex(route)}
                class={[
                  'el-menu-item',
                  { 'is-active': getOverflowMenuIndex(route) === unref(activeMenu) }
                ]}
                role="menuitem"
                onClick={() => menuSelect(getOverflowMenuIndex(route))}
              >
                {getRouteTitle(route.meta)}
              </li>
            ))}
          </ul>
        </div>
      )
    }

    return () => (
      <nav
        id={prefixCls}
        ref={menuWrapRef}
        aria-label={props.rootOnly ? t('layout.mainNavigation') : undefined}
        class={[
          `${prefixCls} ${prefixCls}__${unref(menuMode)}`,
          `${prefixCls}--${props.theme}`,
          'h-[100%] overflow-hidden flex-col bg-[var(--left-menu-bg-color)]',
          {
            'w-[var(--left-menu-min-width)]':
              unref(collapse) &&
              !isTwoColumnLayout(unref(layout)) &&
              unref(menuMode) !== 'horizontal',
            'w-[var(--left-menu-max-width)]':
              !unref(collapse) &&
              !isTwoColumnLayout(unref(layout)) &&
              unref(menuMode) !== 'horizontal'
          }
        ]}
        style={{
          backgroundColor: unref(menuBgColor)
        }}
      >
        {unref(showSecondaryTitle) ? (
          <div class={`${prefixCls}__secondary-title`} title={unref(secondaryTitle)}>
            {unref(secondaryTitle)}
          </div>
        ) : undefined}
        {renderMenuWrap()}
        {renderHorizontalOverflowFallback()}
      </nav>
    )
  }
})
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-menu;

.#{$prefix-cls} {
  position: relative;
  transition: width var(--transition-time-02);

  // 深色主题的底色覆盖放在 src/styles/var.css 里（全局），
  // 不放这儿：scoped + :deep + html.dark 三层嵌套编译出来的选择器不可靠，
  // 实测没压住 el-menu 的内联 background-color。全局那份带 !important 才稳。

  :deep(.#{$elNamespace}-menu) {
    width: 100% !important;
    border-right: none;

    // 设置选中时子标题的颜色
    .is-active {
      & > .#{$elNamespace}-sub-menu__title {
        color: var(--left-menu-text-active-color) !important;
      }
    }

    // 悬停只负责文字色，底色由垂直侧栏块按层级分别给（平铺子菜单不再整块变灰）
    .#{$elNamespace}-sub-menu__title,
    .#{$elNamespace}-menu-item {
      &:hover {
        color: var(--left-menu-text-active-color) !important;
      }
    }

    // 设置选中时的高亮背景和高亮颜色
    .#{$elNamespace}-menu-item.is-active {
      color: var(--left-menu-text-active-color) !important;
      background-color: var(--left-menu-bg-active-color) !important;

      &:hover {
        background-color: var(--left-menu-bg-active-color) !important;
      }
    }

    .#{$elNamespace}-menu-item.is-active {
      position: relative;
    }
  }

  // 折叠时的最小宽度
  :deep(.#{$elNamespace}-menu--collapse) {
    width: var(--left-menu-min-width);

    & > .is-active,
    & > .is-active > .#{$elNamespace}-sub-menu__title {
      position: relative;
      background-color: var(--left-menu-collapse-bg-active-color) !important;
    }
  }

  // 折叠动画的时候，就需要把文字给隐藏掉
  :deep(.horizontal-collapse-transition) {
    .#{$prefix-cls}__title {
      display: none;
    }
  }

  // 垂直菜单
  &__vertical {
    :deep(.#{$elNamespace}-menu--vertical) {
      &:not(.#{$elNamespace}-menu--collapse) .#{$elNamespace}-sub-menu__title,
      .#{$elNamespace}-menu-item {
        padding-right: 0;
      }
    }
  }

  // 水平菜单
  &__horizontal {
    height: calc(var(--top-tool-height)) !important;
    min-width: 0;
    flex-shrink: 1;
    overflow: hidden;

    :deep(.#{$elNamespace}-menu--horizontal) {
      height: calc(var(--top-tool-height));
      min-width: 100%;
      border-bottom: none;
      // 重新设置底部高亮颜色
      & > .#{$elNamespace}-sub-menu.is-active {
        .#{$elNamespace}-sub-menu__title {
          border-bottom-color: var(--el-color-primary) !important;
        }
      }

      .#{$elNamespace}-menu-item.is-active {
        position: relative;

        &::after {
          display: none !important;
        }
      }

      .#{$prefix-cls}__title {
        /* stylelint-disable-next-line */
        max-height: calc(var(--top-tool-height) - 2px) !important;
        /* stylelint-disable-next-line */
        line-height: calc(var(--top-tool-height) - 2px);
      }
    }
  }

  &--header {
    :deep(.#{$elNamespace}-menu) {
      .is-active {
        & > .#{$elNamespace}-sub-menu__title {
          color: var(--el-color-primary) !important;
        }
      }

      .#{$elNamespace}-sub-menu__title,
      .#{$elNamespace}-menu-item {
        &:hover {
          color: var(--el-color-primary) !important;
          background-color: var(--top-header-hover-color) !important;
        }
      }

      .#{$elNamespace}-menu-item.is-active {
        color: var(--el-color-primary) !important;
        background-color: var(--top-header-bg-color) !important;

        &:hover {
          background-color: var(--top-header-hover-color) !important;
        }
      }

      .#{$elNamespace}-menu {
        .#{$elNamespace}-sub-menu__title,
        .#{$elNamespace}-menu-item:not(.is-active) {
          background-color: var(--top-header-bg-color) !important;
        }
      }
    }
  }
}

// 分组子菜单列表：等价于 ElMenuItemGroup 内部 ul，显式去掉浏览器默认列表样式
.v-menu-group__list {
  padding-left: 0;
  margin: 0;
  list-style: none;
}

// 分组容器：纯块级分组，不再继承 Element Plus 的 ul 列表语义样式
.v-menu-group {
  padding: 0;
  margin: 0;
  list-style: none;
}

// 分组之间 / 首页与首个分组之间加细分隔线，层级从「栏目小标题」开始
.el-menu-item + .v-menu-group,
.v-menu-group + .v-menu-group {
  padding-top: 8px;
  margin-top: 8px;
  border-top: 1px solid var(--border-subtle);
}

// 导航分组标题：栏目小标题（12px / 600 / 次要色，无图标，与带图标的一级菜单明显区分）
.v-menu-group > .el-menu-item-group__title {
  padding: 0 !important;
  line-height: normal;
}

.v-menu-group__title {
  display: flex;
  width: 100%;
  height: 30px;
  // 左缘 24px 与一级菜单图标左缘对齐（8px 行外边距 + 16px 基础内距）
  padding: 0 20px 0 24px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--text-secondary);
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: none;
  border-radius: 6px;
  transition: color var(--transition-time-02);
  align-items: center;
  gap: 6px;

  .v-menu-group__label {
    flex: 1;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .v-menu-group__arrow {
    flex: none;
    width: 12px;
    height: 12px;
    font-size: 12px;
    opacity: 0.6;
  }

  &:hover {
    color: var(--text-primary);
  }

  &:focus-visible {
    outline: 2px solid var(--brand-primary);
    outline-offset: -2px;
  }
}

// 二级菜单标题：46px 标题行 + 主色圆点
.#{$prefix-cls}__secondary-title {
  height: 46px;
  padding: 0 18px;
  overflow: hidden;
  font-size: 13px;
  font-weight: 700;
  line-height: 46px;
  color: var(--logo-title-text-color);
  text-overflow: ellipsis;
  white-space: nowrap;
  border-bottom: 1px solid var(--layout-border-color);

  &::before {
    display: inline-block;
    width: 6px;
    height: 6px;
    margin-right: 9px;
    vertical-align: 1px;
    background-color: var(--el-color-primary);
    border-radius: 50%;
    content: '';
    box-shadow: 0 0 0 4px var(--el-color-primary-light-9);
  }
}

.#{$prefix-cls}-overflow-fallback {
  position: fixed;
  top: calc(var(--top-tool-height) + 6px);
  right: clamp(16px, 38vw, 640px);
  z-index: 5000;
  display: none;
  min-width: 200px;

  .#{$elNamespace}-menu {
    border: none;
  }
}

.#{$prefix-cls}__horizontal:has(.#{$elNamespace}-sub-menu__hide-arrow:hover)
  > .#{$prefix-cls}-overflow-fallback,
.#{$prefix-cls}-overflow-fallback:hover,
.#{$prefix-cls}-overflow-fallback.is-open {
  display: block;
}

// 垂直侧栏（白底）层级规范：
//   分组标题 = 栏目小标题：12px / 600 / 次要色 / 无图标，左对齐 20px；
//   一级菜单 = 44px 行，18px 图标 + 14px 标签，左内距 16px（加上 8px 行外边距图标落在 24px）；
//   二级及以下 = 38px 行 / 13px 标签、隐藏图标，缩进由 Element Plus 的 --el-menu-level 公式逐级 +24px；
//   只有真正命中的页面项铺主色浅底 + 左侧 3px 指示条，父级子菜单只加粗着色，避免父子同时高亮。
.#{$prefix-cls}.#{$prefix-cls}__vertical {
  :deep(.#{$elNamespace}-menu) {
    --el-menu-base-level-padding: 16px;
    --el-menu-level-padding: 24px;
    --el-menu-item-height: 44px;
    --el-menu-sub-item-height: 38px;
    --el-menu-item-font-size: 14px;

    .#{$elNamespace}-sub-menu__title,
    .#{$elNamespace}-menu-item {
      position: relative;
      height: var(--el-menu-item-height);
      padding-right: 12px;
      margin: 2px 8px;
      font-size: 14px;
      line-height: var(--el-menu-item-height);
      color: var(--left-menu-text-color) !important;
      background-color: transparent !important;
      border-radius: 10px;
      transition:
        background-color var(--transition-time-02),
        color var(--transition-time-02);

      &:hover {
        color: var(--left-menu-text-active-color) !important;
        background-color: var(--left-menu-bg-light-color) !important;
      }

      &:focus-visible {
        outline: 2px solid var(--brand-primary);
        outline-offset: -2px;
      }
    }

    // 一级图标 18px、与标签间距 8px（覆盖 EP 默认 24px 图标槽 + 5px 边距）
    .#{$elNamespace}-sub-menu__title > .#{$namespace}-icon,
    .#{$elNamespace}-menu-item > .#{$namespace}-icon {
      flex: none;
      width: 18px;
      height: 18px;
      margin-right: 8px;
      font-size: 18px !important;
    }

    .#{$elNamespace}-sub-menu__icon-arrow {
      right: 12px;
      font-size: 12px;
      color: var(--text-placeholder);
    }

    // 父级子菜单：当前路径经过时只加粗 + 主色文字，不铺底色
    .#{$elNamespace}-sub-menu.is-active > .#{$elNamespace}-sub-menu__title,
    .#{$elNamespace}-sub-menu.is-opened > .#{$elNamespace}-sub-menu__title {
      font-weight: 600;
      color: var(--left-menu-text-active-color) !important;
    }

    .#{$elNamespace}-sub-menu.is-active
      > .#{$elNamespace}-sub-menu__title
      .#{$elNamespace}-sub-menu__icon-arrow {
      color: var(--left-menu-text-active-color);
    }

    // 真正命中的页面项：主色浅底 + 左侧指示条
    .#{$elNamespace}-menu-item.is-active {
      font-weight: 600;
      color: var(--left-menu-text-active-color) !important;
      background-color: var(--left-menu-bg-active-color) !important;

      &:hover {
        background-color: var(--left-menu-bg-active-color) !important;
      }

      &::before {
        position: absolute;
        top: 50%;
        left: 5px;
        width: 3px;
        height: 18px;
        background-color: var(--left-menu-text-active-color);
        border-radius: 3px;
        content: '';
        transform: translateY(-50%);
      }
    }

    // 二级及以下：不再整块灰底，缩进逐级递增（EP 按 --el-menu-level 计算），隐藏图标、字号降一档
    .#{$elNamespace}-menu--inline {
      padding: 0;

      .#{$elNamespace}-sub-menu__title,
      .#{$elNamespace}-menu-item {
        height: var(--el-menu-sub-item-height);
        padding-right: 10px;
        margin: 1px 8px;
        font-size: 13px;
        line-height: var(--el-menu-sub-item-height);
        border-radius: 8px;
      }

      .#{$elNamespace}-sub-menu__title > .#{$namespace}-icon,
      .#{$elNamespace}-menu-item > .#{$namespace}-icon {
        display: none;
      }

      .#{$elNamespace}-sub-menu__icon-arrow {
        right: 10px;
      }

      .#{$elNamespace}-menu-item.is-active::before {
        left: 4px;
        height: 14px;
      }

      // 三级及以下再降一档字号与行高，层级不再只靠缩进表达
      .#{$elNamespace}-menu--inline {
        .#{$elNamespace}-sub-menu__title,
        .#{$elNamespace}-menu-item {
          height: 34px;
          font-size: 12px;
          line-height: 34px;
        }
      }
    }
  }

  // 一级菜单上下留白（上游 .el-menu padding 8px 0），内联子菜单不加
  :deep(.#{$elNamespace}-menu--vertical) {
    padding-top: 6px;
    padding-bottom: 12px;
  }

  // 折叠态：一级项图标居中、48×46 命中块，选中沿用收起选中色
  :deep(.#{$elNamespace}-menu--collapse) {
    & > .#{$elNamespace}-menu-item,
    & > .#{$elNamespace}-sub-menu > .#{$elNamespace}-sub-menu__title {
      height: 46px;
      padding: 0 !important;
      margin: 3px 8px;
      line-height: 46px;
      justify-content: center;
    }

    & > .#{$elNamespace}-menu-item > .#{$namespace}-icon,
    & > .#{$elNamespace}-sub-menu > .#{$elNamespace}-sub-menu__title > .#{$namespace}-icon {
      width: 22px;
      height: 22px;
      margin-right: 0;
      font-size: 22px !important;
    }

    &
      > .#{$elNamespace}-sub-menu
      > .#{$elNamespace}-sub-menu__title
      .#{$elNamespace}-sub-menu__icon-arrow {
      display: none;
    }

    & > .#{$elNamespace}-menu-item.is-active::before {
      display: none;
    }

    & > .#{$elNamespace}-menu-item.is-active,
    & > .#{$elNamespace}-sub-menu.is-active > .#{$elNamespace}-sub-menu__title {
      background-color: var(--left-menu-bg-active-color) !important;
    }
  }
}

// 水平菜单：pill 上下内缩至 38px，底部高亮线隐藏（边框宽度保留，不改变菜单项宽度与 More 溢出计算）
.#{$prefix-cls}.#{$prefix-cls}__horizontal {
  :deep(.#{$elNamespace}-menu--horizontal) {
    & > .#{$elNamespace}-menu-item,
    & > .#{$elNamespace}-sub-menu > .#{$elNamespace}-sub-menu__title {
      position: relative;
      isolation: isolate;

      &,
      &:hover {
        background-color: transparent !important;
        border-bottom-color: transparent !important;
      }

      &::before {
        position: absolute;
        z-index: -1;
        border-radius: 10px;
        content: '';
        transition: background-color var(--transition-time-02);
        inset: calc((100% - 38px) / 2) 2px;
      }

      &:hover::before {
        background-color: var(--top-header-hover-color);
      }
    }

    & > .#{$elNamespace}-menu-item.is-active,
    & > .#{$elNamespace}-sub-menu.is-active > .#{$elNamespace}-sub-menu__title {
      &,
      &:hover {
        background-color: transparent !important;
        border-bottom-color: transparent !important;
      }

      &::before {
        background-color: color-mix(in srgb, var(--el-color-primary) 12%, transparent);
      }
    }
  }
}
</style>

<style lang="scss">
$prefix-cls: #{$namespace}-menu-popper;

.#{$prefix-cls}--vertical,
.#{$prefix-cls}--horizontal {
  // 设置选中时子标题的颜色
  .is-active {
    & > .el-sub-menu__title {
      color: var(--left-menu-text-active-color) !important;
    }
  }

  // 设置子菜单悬停的高亮和背景色
  .el-sub-menu__title,
  .el-menu-item {
    &:hover {
      color: var(--left-menu-text-active-color) !important;
      background-color: var(--left-menu-bg-color) !important;
    }
  }

  // 设置选中时的高亮背景
  .el-menu-item.is-active {
    position: relative;
    background-color: var(--left-menu-bg-active-color) !important;

    &:hover {
      background-color: var(--left-menu-bg-active-color) !important;
    }
  }
}

// 折叠菜单的子菜单弹层过长时，限制在视口内并滚动（多级子菜单已 teleported，不会被裁切）
.#{$prefix-cls}--vertical .el-menu--popup {
  max-height: calc(100vh - 16px);
  overflow-y: auto;

  &::-webkit-scrollbar {
    width: 6px;
    background-color: transparent;
  }

  &::-webkit-scrollbar-thumb {
    background-color: rgb(144 147 153 / 30%);
    border-radius: 4px;
  }
}

.#{$prefix-cls}--header {
  .is-active {
    & > .el-sub-menu__title {
      color: var(--el-color-primary) !important;
    }
  }

  .el-sub-menu__title,
  .el-menu-item {
    &:hover {
      color: var(--el-color-primary) !important;
      background-color: var(--top-header-hover-color) !important;
    }
  }

  .el-menu-item.is-active {
    background-color: var(--top-header-bg-color) !important;

    &:hover {
      background-color: var(--top-header-hover-color) !important;
    }
  }
}

// 弹层圆角、边框与阴影，菜单项圆角；背景与文字颜色仍取主题变量
.#{$prefix-cls}--vertical,
.#{$prefix-cls}--horizontal {
  // 弹层菜单项高度 40px，垂直 / 横向弹层统一
  --el-menu-item-height: 40px;
  --el-menu-sub-item-height: 40px;
  --el-menu-horizontal-sub-item-height: 40px;

  overflow: hidden;
  border: 1px solid var(--layout-border-color) !important;
  border-radius: 12px !important;
  box-shadow: var(--layout-shadow) !important;

  .el-menu--popup {
    padding: 6px;
  }

  .el-sub-menu__title,
  .el-menu-item {
    margin: 2px 0;
    border-radius: 8px;
  }
}

// 侧栏折叠弹层的悬停底色（头部主题弹层沿用上方 --header 规则）
.#{$prefix-cls}--vertical:not(.#{$prefix-cls}--header) {
  .el-sub-menu__title,
  .el-menu-item:not(.is-active) {
    &:hover {
      background-color: color-mix(
        in srgb,
        var(--left-menu-text-active-color) 10%,
        transparent
      ) !important;
    }
  }
}

// 横向弹层选中项：600 字重 + 主色浅底；自定义 More 弹层在组件内，需高于组件内 header 选中规则
.#{$prefix-cls}--horizontal .el-menu--popup .el-menu-item.is-active,
.#{$namespace}-menu-overflow-fallback.#{$prefix-cls}--horizontal
  .el-menu.el-menu--popup
  .el-menu-item.is-active {
  &,
  &:hover {
    font-weight: 600;
    background-color: var(--el-color-primary-light-9) !important;
  }
}
</style>
