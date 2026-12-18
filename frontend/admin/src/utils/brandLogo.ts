import { computed } from 'vue'
import { useBrandStore } from '@/store/modules/brand'
import { useAppStore } from '@/store/modules/app'

/**
 * 品牌 Logo 的唯一取图入口。
 *
 * 后台「品牌设置」上传 logoLight / logoDark / logoMark / favicon 后，
 * brandStore.config 会变，所有调用点的 computed 自动重算，不需要改任何代码。
 *
 * kind 决定「按尺寸/用途取哪一张」，避免把 512 的方形 mark 塞进横版位、
 * 或把白底浅色图贴到深色顶栏上变成白色圆盘：
 *   - full    大尺寸 / 横版位（登录页顶栏、侧栏展开）：按主题取 logoDark / logoLight
 *   - mark    方形小图标（顶栏角标、消息、锁屏、二维码中心、首屏 loading）：按主题取深色/浅色 mark
 *   - onDark  明确放在深色背景上的小图标（深蓝顶栏右上角头像位）：固定用透明白版
 *   - favicon 浏览器标签图标
 *
 * 降级链只保留「项目自带资源」作为接口挂掉时的兜底，业务上仍以后台配置为准。
 */
export type LogoKind = 'full' | 'mark' | 'favicon' | 'onDark'

export function useBrandLogo(kind: LogoKind = 'mark') {
  const brandStore = useBrandStore()
  const appStore = useAppStore()

  return computed(() => {
    const cfg = brandStore.config
    // DOM class 是唯一真相源：截图/自动化环境里 store 状态与 DOM 可能不同步
    const dark =
      appStore.getIsDark || document.documentElement.classList.contains('dark')

    const lightMark = cfg?.logoMark || '/logo-mark.png'
    const darkMark = cfg?.logoDark || lightMark

    if (kind === 'favicon') {
      return cfg?.favicon || lightMark
    }

    // 顶栏是品牌深蓝底，与主题无关；浅色版白底不透明会露出白色圆盘
    if (kind === 'onDark') {
      return cfg?.logoDark || '/logo-mark-dark.png'
    }

    if (kind === 'full') {
      const light = cfg?.logoLight || cfg?.logoMark || lightMark
      return dark ? cfg?.logoDark || light : light
    }

    return dark ? darkMark : lightMark
  })
}


/**
 * 侧栏 Logo 组件专用：同时拿浅色版与深色版两张，由 CSS 按 html.dark 切换。
 * 这个组件刻意不用 JS 判断主题（class 是唯一真相源，store 与 DOM 可能不同步）。
 */
export function useBrandLogoPair() {
  const brandStore = useBrandStore()
  return {
    light: computed(
      () => brandStore.config?.logoLight || brandStore.config?.logoMark || '/logo-mark.png'
    ),
    dark: computed(() => brandStore.config?.logoDark || '')
  }
}
