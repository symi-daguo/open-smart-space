import { defineStore } from 'pinia'
import { ref } from 'vue'
import { store } from '../index'
import { useAppStore } from './app'
import { useCache } from '@/hooks/web/useCache'
import { setCssVar } from '@/utils'
import { mix } from '@/utils/color'
import { getBrandConfig, BRAND_THEMES, type BrandConfigVO } from '@/api/saas/brand'

const { wsCache } = useCache()

/** 品牌配置在本地缓存多久。刷新时先用缓存立即渲染，再异步拉最新值，避免标题闪烁。 */
const CACHE_KEY_BRAND = 'SAAS_BRAND_CONFIG'

/** 上一次生效的品牌名，用于换名时保留「- 页面名」后缀 */
const KEY_LAST_BRAND_NAME = 'SAAS_BRAND_LAST_NAME'

/** 兜底色：接口挂掉时的最低保障，取预设主题 default */
const FALLBACK = {
  primary: '#2157AC',
  primaryEnd: '#2E6BD6',
  accent: '#0FA99A'
}

export const useBrandStore = defineStore('brand', () => {
  const config = ref<BrandConfigVO | null>(null)
  const loaded = ref(false)

  /**
   * 从后端拉取品牌配置
   *
   * 失败不抛异常：品牌配置是「锦上添花」，接口挂了也不能让整个应用起不来，
   * 用本地缓存或兜底值继续跑。
   */
  const load = async (): Promise<BrandConfigVO | null> => {
    try {
      const data = (await getBrandConfig()) as unknown as BrandConfigVO
      if (data && data.brandName) {
        config.value = data
        wsCache.set(CACHE_KEY_BRAND, data)
        applyToDom(data)
        loaded.value = true
        return data
      }
    } catch (e) {
      // 静默降级，不打断启动流程
      console.warn('[brand] 品牌配置加载失败，使用本地缓存或默认值', e)
    }
    // 退化路径：本地缓存 → 什么都不做（保留 .env 里的兜底标题）
    const cached = wsCache.get(CACHE_KEY_BRAND) as BrandConfigVO | null
    if (cached && cached.brandName) {
      config.value = cached
      applyToDom(cached)
      loaded.value = true
      return cached
    }
    return null
  }

  /**
   * 把品牌配置注入 DOM
   *
   * 这一步是全站生效的关键：
   *  - 浏览器标题（appStore.title 被 useTitle 与 Logo 组件共同读取）
   *  - 标签图标 favicon
   *  - 主色与强调色（CSS 变量 + Element Plus 色阶）
   *
   * 所有值都来自后端，前端代码里不写任何品牌字面量。
   */
  const applyToDom = (data: BrandConfigVO) => {
    const appStore = useAppStore()

    // 1. 标题：改 appStore.title 后，useTitle 与侧栏 Logo 会一起跟着变
    if (data.brandName) {
      appStore.setTitle(data.brandName)
      applyTitle(data.brandName)
    }

    // 2. favicon：有配置就换，没有就保留默认
    if (data.favicon) {
      setFavicon(data.favicon)
    }

    // 2b. 静态 HTML 里的 logo（首屏 loading 等拿不到 Pinia）：直接按 data-brand-logo 标记换 src。
    //     深色主题用透明白版，避免白底方形图贴在深色顶栏上出现白色圆盘。
    const dark = document.documentElement.classList.contains('dark')
    const lightMark = data.logoMark || data.logoLight || '/logo-mark.png'
    const currentMark = dark ? data.logoDark || lightMark : lightMark
    document.querySelectorAll<HTMLImageElement>('img[data-brand-logo]').forEach((el) => {
      const kind = el.dataset.brandLogo
      el.src = kind === 'favicon' ? data.favicon || lightMark : currentMark
    })

    // 顶栏用户头像位：ElAvatar 内部会缓存 src，Vue 的 computed 更新传不进去。
    // 这里只对「当前显示的是品牌占位图」的 img 做兜底替换，
    // 用户自己上传的真人头像不受影响。
    document.querySelectorAll<HTMLImageElement>('.el-avatar img').forEach((el) => {
      const cur = el.getAttribute('src') || ''
      if (/logo-mark|favicon\.(png|svg)/.test(cur)) {
        el.src = currentMark
      }
    })

    // 3. 配色：主题预设 + colorConfig 逐项覆盖
    const preset = BRAND_THEMES.find((t) => t.code === data.themeCode) || BRAND_THEMES[0]
    let colors = { primary: preset.primary, primaryEnd: preset.primaryEnd, accent: preset.accent }

    if (data.colorConfig) {
      try {
        const parsed = typeof data.colorConfig === 'string' ? JSON.parse(data.colorConfig) : data.colorConfig
        colors = {
          primary: parsed.primary || colors.primary,
          primaryEnd: parsed.primaryEnd || colors.primaryEnd,
          accent: parsed.accent || colors.accent
        }
      } catch {
        // colorConfig 存了非法 JSON 时用预设主题，不让界面变黑白
      }
    }
    applyColors(colors)
    sessionStorage.setItem(KEY_LAST_BRAND_NAME, data.brandName)
  }

  /**
   * 换品牌名时只替换标题前缀，保留「- 页面名」后缀
   *
   * 路由守卫（permission.ts）用 useTitle 设的标题格式是「品牌名 - 页面名」，
   * 如果这里直接 `document.title = brandName`，「- 登录」「- 品牌设置」就丢了。
   * 而且换品牌名后，后缀还得跟着保留，所以要按三种情况处理。
   */
  const applyTitle = (brandName: string) => {
    const fallback = import.meta.env.VITE_APP_TITLE as string
    const current = document.title || ''
    const lastName = sessionStorage.getItem(KEY_LAST_BRAND_NAME)

    if (lastName && current.includes(lastName)) {
      // 已加载过一次（品牌页保存后即时生效走这条）
      document.title = current.replace(lastName, brandName)
    } else if (current.startsWith(fallback)) {
      // 首次加载：路由守卫已用 .env 兜底值设好「兜底名 - 页面名」
      document.title = brandName + current.slice(fallback.length)
    } else if (!current) {
      document.title = brandName
    }
    // 其余情况（标题里既没有旧品牌名也不是兜底值）保持不动，避免误改
  }

  const setFavicon = (href: string) => {
    let link = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (!link) {
      link = document.createElement('link')
      link.rel = 'icon'
      document.head.appendChild(link)
    }
    link.href = href
  }

  /**
   * 深色主题下主色往白色混的比例
   *
   * <p>同一个色值放在 #141414 上，感知亮度比在白底上低 15~20% ——
   * 品牌色 #2157ac 直接用在深色界面上会「陷进去」，日历选中、按钮、开关都发闷发灰。
   * 往白混 12% 正好把它拉回「在深底上跳出来」的亮度（#2157ac → #645ce8），
   * 又不会亮到失去品牌感。
   *
   * <p>用比例不用写死色值：品牌色是后台可配的（餐饮橙、科技蓝都能换），
   * 写死 #6366f1 会让别的品牌色在深色下失效。
   */
  const DARK_LIFT = 0.12

  const applyColors = (colors: { primary: string; primaryEnd: string; accent: string }) => {
    const appStore = useAppStore()

    /*
     * 以 DOM 上的 dark class 为准，不看 appStore.isDark。
     *
     * 实测踩过：DOM 已经挂了 dark（页面确实是深色），但 localStorage 里没有 IS_DARK，
     * 于是 appStore.isDark 取默认值 false —— 两者不一致，深色界面被塞进了浅色的主色，
     * 表现就是「深色下主色发闷、怎么改 CSS 都不生效」（因为这里是内联样式，优先级最高）。
     * 主题 class 才是真正生效的那一层，判断跟着它走。
     */
    /*
     * 只存「原色基线」，深浅派生交给 CSS 的 color-mix。
     *
     * 为什么不在 JS 里判断深浅：applyColors 是异步加载品牌配置后跑的，
     * 那一刻 DOM 上的 dark class 可能还没挂（实测就是没挂），于是永远算成浅色；
     * 而且主题切换后这里不会重跑，切回深色也不会重新算。
     * 把判断放到 CSS 里，class 一变变量就跟着变，没有时序问题。
     */
    setCssVar('--brand-primary-base', colors.primary)
    setCssVar('--el-color-primary-base', colors.primary)

    const isDarkNow = document.documentElement.classList.contains('dark')
    const primary = isDarkNow ? mix('#ffffff', colors.primary, DARK_LIFT) : colors.primary

    // 品牌变量（base.css 与 brand.css 都读这几个）
    setCssVar('--brand-primary', primary)
    setCssVar('--brand-primary-end', colors.primaryEnd)
    setCssVar('--brand-accent', colors.accent)
    // 渐变仍用原色：主色和终点本来就是一对搭好的色，单独提亮一个会「一头亮一头暗」
    setCssVar(
      '--brand-gradient',
      `linear-gradient(135deg, ${colors.primary} 0%, ${colors.primaryEnd} 100%)`
    )

    // 登录页左侧背景：主色压到极深（往黑色混 82%），既有品牌感又不抢内容
    // 这样换主题（如餐饮橙）时登录页也跟着变，不用改图片
    setCssVar('--brand-login-bg', mix('#000000', colors.primary, 0.82))

    // Element Plus 主色 + 色阶（浅色档往白色混，深色档往黑色混）
    setCssVar('--el-color-primary', primary)
    appStore.theme.elColorPrimary = primary
    const mixBase = isDarkNow ? '#000000' : '#ffffff'
    ;[3, 5, 7, 8, 9].forEach((v) => {
      setCssVar(`--el-color-primary-light-${v}`, mix(mixBase, primary, v / 10))
    })
    setCssVar('--el-color-primary-dark-2', mix(mixBase, primary, 0.2))

    // 语义成功色用品牌强调色，让「在线/已完工」跟着品牌走
    setCssVar('--color-success', colors.accent)
    setCssVar('--el-color-success', colors.accent)
    appStore.setAllColorRgbVars()

    // 浏览器地址栏 / 状态栏主题色跟随品牌主色（与 index.html 静态兜底一致）
    const themeMeta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]')
    if (themeMeta) themeMeta.content = colors.primary
  }

  /**
   * 后台「品牌设置」保存后调用：除了把标题/配色/favicon 写进 DOM，
   * 还必须更新 config.value —— 所有组件通过 useBrandLogo() 的 computed 读它，
   * 少了这一步就会出现「上传了新 Logo，但顶栏/登录页/消息图标还是旧图」。
   */
  const applyConfig = (data: BrandConfigVO) => {
    config.value = data
    loaded.value = true
    wsCache.set(CACHE_KEY_BRAND, data)
    applyToDom(data)
  }

  const reset = () => {
    config.value = null
    loaded.value = false
    wsCache.delete(CACHE_KEY_BRAND)
    sessionStorage.removeItem(KEY_LAST_BRAND_NAME)
  }

  return { config, loaded, load, applyToDom, applyConfig, reset }
})

/** 非组件环境（main.ts）使用 */
export const useBrandStoreWithOut = () => useBrandStore(store)
