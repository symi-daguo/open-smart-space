/**
 * 品牌运行时注入
 *
 * 职责：把后端返回的品牌配置（名称 / 配色 / logo）写到 DOM 上，
 * 让 Element Plus 与自研组件同时生效，不需要重新构建。
 *
 * 三条硬约束：
 *   1. 品牌可空 —— 新租户没传 logo 时必须能用文字兜底，不能白屏
 *   2. 语义色不变 —— 只覆写 brand-* 与 el-color-primary 系列，success/warning/error 不碰
 *   3. 失败可降级 —— 接口挂了用默认值，不能让整个应用起不来
 */

import {
  BRAND_PRIMARY,
  BRAND_PRIMARY_END,
  ACCENT_TEAL,
  THEMES,
  type BrandColors,
  type ThemeCode,
} from './tokens'

/** 后端 /api/brand/current 的返回结构 */
export interface BrandConfig {
  brandName: string
  brandShort: string
  slogan?: string
  logoLight?: string | null
  logoDark?: string | null
  logoMark?: string | null
  favicon?: string | null
  themeCode?: ThemeCode
  colorConfig?: Partial<BrandColors>
  copyright?: string
}

/** 默认品牌：接口失败时的兜底 */
export const DEFAULT_BRAND: BrandConfig = {
  // 依确认书 §3：brandName = 平台全称，brandShort = 品牌 logo 文字，copyright 用 logo 文字。
  brandName: '智能空间平台',
  brandShort: '平台',
  slogan: '智能家居全链路数字化平台',
  themeCode: 'default',
  colorConfig: {
    primary: BRAND_PRIMARY,
    primaryEnd: BRAND_PRIMARY_END,
    accent: ACCENT_TEAL,
  },
  copyright: '© 2026 智能空间平台',
}

/**
 * 由主色推导 Element Plus 需要的色阶。
 *
 * Element Plus 的主题变量需要 light-3/5/7/8/9 与 dark-2 共 6 档，
 * 全部由主色混合白/黑得到，不预置 10 个常量。
 */
export function buildColorScales(hex: string) {
  const rgb = hexToRgb(hex)
  if (!rgb) return {}
  const mix = (ratio: number, target: 'white' | 'black') => {
    const t = target === 'white' ? 255 : 0
    const r = Math.round(rgb.r + (t - rgb.r) * ratio)
    const g = Math.round(rgb.g + (t - rgb.g) * ratio)
    const b = Math.round(rgb.b + (t - rgb.b) * ratio)
    return `#${toHex(r)}${toHex(g)}${toHex(b)}`
  }
  return {
    'light-3': mix(0.3, 'white'),
    'light-5': mix(0.5, 'white'),
    'light-7': mix(0.7, 'white'),
    'light-8': mix(0.8, 'white'),
    'light-9': mix(0.9, 'white'),
    'dark-2': mix(0.2, 'black'),
  }
}

function hexToRgb(hex: string) {
  const m = /^#?([a-f\d]{2})([a-f\d]{2})([a-f\d]{2})$/i.exec(hex.trim())
  return m ? { r: parseInt(m[1], 16), g: parseInt(m[2], 16), b: parseInt(m[3], 16) } : null
}

function toHex(n: number) {
  return Math.max(0, Math.min(255, n)).toString(16).padStart(2, '0')
}

/**
 * 把品牌配置注入 DOM。
 *
 * @param config 后端返回的品牌配置（可缺字段）
 * @param root   注入目标，默认 documentElement
 */
export function applyBrand(config: BrandConfig | null | undefined, root: HTMLElement = document.documentElement) {
  const brand = { ...DEFAULT_BRAND, ...(config ?? {}) }

  // 主题色：colorConfig 优先，否则取主题预设，再退默认
  const themeColors = brand.themeCode ? THEMES[brand.themeCode]?.colors : undefined
  const colors: BrandColors = {
    primary: brand.colorConfig?.primary || themeColors?.primary || BRAND_PRIMARY,
    primaryEnd: brand.colorConfig?.primaryEnd || themeColors?.primaryEnd || BRAND_PRIMARY_END,
    accent: brand.colorConfig?.accent || themeColors?.accent || ACCENT_TEAL,
  }

  const set = (k: string, v: string) => root.style.setProperty(k, v)

  // ① 自有 brand 变量
  set('--brand-primary', colors.primary)
  set('--brand-primary-end', colors.primaryEnd)
  set('--brand-accent', colors.accent)
  set('--brand-gradient', `linear-gradient(135deg, ${colors.primary} 0%, ${colors.primaryEnd} 100%)`)

  // ② Element Plus 主色（只动 primary 系列，语义色不碰）
  set('--el-color-primary', colors.primary)
  const scales = buildColorScales(colors.primary)
  Object.entries(scales).forEach(([k, v]) => set(`--el-color-primary-${k}`, v))

  // ③ 文档标题与图标
  if (typeof document !== 'undefined') {
    document.title = brand.brandName
    if (brand.favicon) {
      let link = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
      if (!link) {
        link = document.createElement('link')
        link.rel = 'icon'
        document.head.appendChild(link)
      }
      link.href = brand.favicon
    }
    // 供 CSS 读取品牌名（如登录页大标题）
    document.documentElement.dataset.brandName = brand.brandName
    document.documentElement.dataset.brandShort = brand.brandShort
  }

  return brand
}

/** 品牌名兜底：有 logo 用图，没有用文字（主色渲染） */
export function resolveLogo(brand: BrandConfig, variant: 'light' | 'dark' | 'mark' = 'light'): {
  type: 'image' | 'text'
  src?: string
  text: string
} {
  const src =
    variant === 'dark' ? brand.logoDark : variant === 'mark' ? brand.logoMark : brand.logoLight
  if (src) return { type: 'image', src, text: brand.brandName }
  const text = variant === 'mark' ? brand.brandShort : brand.brandName
  return { type: 'text', text }
}
