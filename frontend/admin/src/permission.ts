import router from './router'
import type { RouteLocationNormalizedLoaded, RouteRecordRaw } from 'vue-router'
import { isRelogin } from '@/config/axios/service'
import { getAccessToken } from '@/utils/auth'
import { useTitle } from '@/hooks/web/useTitle'
import { useNProgress } from '@/hooks/web/useNProgress'
import { usePageLoading } from '@/hooks/web/usePageLoading'
import { useDictStoreWithOut } from '@/store/modules/dict'
import { useUserStoreWithOut } from '@/store/modules/user'
import { usePermissionStoreWithOut } from '@/store/modules/permission'
import { parseRouteLocation } from '@/utils/routeParams'

// 已注册业务模块一级路径：登录后直接访问未授权的模块页面时，落到 403 而不是 404，
// 让“无权限”与“地址写错”有明确区分（真实不存在的路径仍走 404）。
const knownModulePrefixes = [
  '/customer',
  '/product',
  '/plan',
  '/contract',
  '/project',
  '/purchase',
  '/stock',
  '/iot',
  '/aftersale',
  '/fms',
  '/stats',
  '/kb',
  '/agent',
  '/org',
  '/platform',
  '/system',
  '/infra',
  '/edu',
  '/bpm',
  '/screen'
]

const isKnownModulePath = (path: string) =>
  knownModulePrefixes.some((prefix) => path === prefix || path.startsWith(`${prefix}/`))

const isWildcardNotFound = (to: RouteLocationNormalizedLoaded | { name?: unknown }) =>
  to.name === '' || to.name === '404Page'

const { start, done } = useNProgress()

const { loadStart, loadDone } = usePageLoading()

// 路由不重定向白名单
const whiteList = [
  '/login',
  '/social-login',
  '/auth-redirect',
  '/bind',
  '/register',
  '/oauthLogin/gitee',
  '/pms/kb/document/share',
  // 大屏：局域网电视直接打开，不需要登录。
  // 安全边界靠后端 /saas/screen/public/** 控制 —— 那个控制器只返回聚合数字，
  // 客户名、金额、供应商这些一概不给。其余接口一律要登录。
  '/screen',
  // 客户分享页：点开链接的是客户，他没有后台账号，也不该为了看方案去注册。
  // 安全边界压在 32 位 SecureRandom token 上，后端另外做数据裁剪（价格一律不下发）。
  '/share',
  /*
   * 交付册打印页：客户要从分享链接里自己存一份高清 PDF，不能要求他登后台。
   *
   * 放开的是**页面**，不是数据：
   *   ?token=xxx → 走公开接口 /saas/plan/share/public/{token}，token 就是凭据
   *   ?id=xxx    → 走内部接口 getPlanDoc，未登录直接 401，拿不到任何东西
   * 所以白名单加这一条不会泄露数据，只是别让客户卡在登录页上。
   */
  '/plan/doc-print',
  /*
   * 投屏演示页：电视浏览器打开时没有登录态，必须能进页面。
   *
   * 放开的是**页面**，不是数据：
   *   带 ?token=xxx → 走公开接口 /saas/plan/share/public/{token}，token 就是凭据
   *   不带 token    → 走内部接口 designer/get，那个有 @PreAuthorize，未登录直接 401
   * 所以白名单加这一条不会让方案数据变成公开的，只是别让电视卡在登录页上。
   */
  '/plan/viewer'
]

// 路由加载前
router.beforeEach(async (to, from, next) => {
  start()
  loadStart()
  /*
   * 报名短链必须无条件放行，且要放在 getAccessToken() 分支之前。
   * /s/:key 是动态路由，白名单的下标那一段只在「没有 token」时才会走到；
   * 学员手机里残留一个过期 token 时，会进到下面的菜单权限判断，
   * 而菜单里没有 /s 这条，结果就是白屏。这里直接短路。
   */
  if (to.path === '/s' || to.path.startsWith('/s/')) {
    next()
    return
  }
  if (getAccessToken()) {
    if (to.path === '/login') {
      next({ path: '/' })
    } else {
      const dictStore = useDictStoreWithOut()
      const userStore = useUserStoreWithOut()
      const permissionStore = usePermissionStoreWithOut()
      // 异步加载字典
      // 另外，间接 issue：https://gitee.com/yudaocode/yudao-ui-admin-vue3/issues/ID9FLI
      if (!dictStore.getIsSetDict) {
        dictStore.setDictMap().then()
      }
      if (!userStore.getIsSetUser) {
        isRelogin.show = true
        await userStore.setUserInfoAction()
        isRelogin.show = false
        // 后端过滤菜单
        await permissionStore.generateRoutes()
        permissionStore.getAddRouters.forEach((route) => {
          router.addRoute(route as unknown as RouteRecordRaw) // 动态添加可访问路由表
        })
        const redirectPath = from.query.redirect
        // 修复跳转时不带参数的问题
        const redirect = typeof redirectPath === 'string' ? redirectPath : to.fullPath
        const redirectLocation = parseRouteLocation(redirect)
        const nextData =
          to.fullPath === redirect
            ? { ...to, replace: true }
            : { ...redirectLocation, replace: true }
        next(nextData)
      } else {
        if (isWildcardNotFound(to) && isKnownModulePath(to.path)) {
          next({ path: '/403', query: { from: to.fullPath }, replace: true })
          return
        }
        next()
      }
    }
  } else {
    if (whiteList.some((path) => to.path === path || to.path.startsWith(`${path}/`))) {
      next()
    } else {
      next(`/login?redirect=${encodeURIComponent(to.fullPath)}`) // 否则全部重定向到登录页
    }
  }
})

router.afterEach((to) => {
  useTitle(to?.meta?.title as string)
  done() // 结束Progress
  loadDone()
})
