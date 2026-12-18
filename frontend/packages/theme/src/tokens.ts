/**
 * 设计 token —— 视觉语言定稿
 *
 * 来源与取舍：
 *   · 结构（三区布局、表头无竖线、卡片圆角）参考同行业成熟产品的做法
 *   · 色彩语言取本项目自有体系：靛蓝主色 + 青绿点缀，比常见的电商蓝更沉、更适合长时间看表格
 *   · 无障碍规范参考通用最佳实践（图标用 SVG、焦点态可见、尊重 reduced-motion）
 *
 * 规约（硬性）：
 *   1. 品牌渐变仅用于主按钮与 AI 强调元素，卡片背景一律纯色
 *   2. 颜色只能通过 CSS 变量使用，组件里禁止硬编码色值
 *   3. 语义色不随主题变 —— 「红 = 施工中」是行业约定，换主题也不能改
 */

// ============================================================
// 一、品牌色（租户可覆盖，默认值如下）
// ============================================================

/** 主色：靛蓝。比电商蓝更沉，长表格阅读不刺眼 */
export const BRAND_PRIMARY = '#4F46E5'

/** 主色渐变终点：紫罗兰。用于 AI 功能与强调按钮 */
export const BRAND_PRIMARY_END = '#6D3BEF'

/** 主色渐变（仅主按钮 / AI 强调） */
export const BRAND_GRADIENT = `linear-gradient(135deg, ${BRAND_PRIMARY} 0%, ${BRAND_PRIMARY_END} 100%)`

/** 点缀色：青绿。在线状态、设备已连接、场景启用等「区别于主色」的强调 */
export const ACCENT_TEAL = '#0FB5A5'

/** 墨色：正文与顶栏底色。比纯黑柔和，长文阅读更舒适 */
export const INK = '#1C1B2E'

// ============================================================
// 二、语义色（不随主题变）
// ============================================================

export const COLOR = {
  /** 成功 / 已完工 / 盈利 */
  success: '#0FB5A5',
  successBg: '#E6F7F5',

  /** 警告 / 待开工 / 待审批 */
  warning: '#F59E0B',
  warningBg: '#FEF6E7',

  /**
   * 错误 / 异常 / 超期
   * 注意：「施工中」也用这个色 —— 施工=动工=红，是行业约定，不是错误语义
   */
  error: '#EF4444',
  errorBg: '#FDECEC',

  /** 信息 / 提示 */
  info: '#4F46E5',
  infoBg: '#EEECFD',
} as const

// ============================================================
// 三、中性色
// ============================================================

export const NEUTRAL = {
  /** 顶栏（深墨） */
  navbar: '#1C1B2E',
  navbarHover: '#2A2840',

  /** 侧栏（白） */
  sider: '#FFFFFF',
  siderActiveBg: '#EEECFD',
  siderActiveText: '#4F46E5',

  /** 页面底色（浅灰蓝，把白卡片衬出来） */
  pageBg: '#F5F6FA',

  /** 卡片 / 容器 */
  container: '#FFFFFF',

  /** 表头 */
  tableHeader: '#F8F8F8',
  tableRowHover: '#FAFAFC',
  tableBorder: '#F0F0F4',

  /** 文字 */
  textPrimary: '#1C1B2E',
  textRegular: '#4A4A5C',
  textSecondary: '#8A8A9E',
  textDisabled: '#B8B8C8',
  textInverse: '#FFFFFF',

  /** 边框 */
  border: '#E8E8EF',
  borderLight: '#F2F2F7',
} as const

// ============================================================
// 四、圆角与阴影
// ============================================================

export const RADIUS = {
  sm: '4px',
  base: '6px',
  lg: '8px',
  xl: '12px',
  full: '9999px',
} as const

/** 双层柔和阴影，比单层更有层次且不脏 */
export const SHADOW = {
  none: 'none',
  card: '0 1px 2px rgba(28, 27, 46, .04), 0 4px 16px rgba(28, 27, 46, .06)',
  cardHover: '0 2px 4px rgba(28, 27, 46, .06), 0 8px 24px rgba(28, 27, 46, .08)',
  popup: '0 6px 16px rgba(28, 27, 46, .08), 0 12px 32px rgba(28, 27, 46, .12)',
  /** 品牌色光晕，仅用于主按钮 hover */
  brandGlow: '0 4px 16px rgba(79, 70, 229, .28)',
} as const

// ============================================================
// 五、间距与字号（4 的倍数）
// ============================================================

export const SPACE = {
  xxs: '4px',
  xs: '8px',
  sm: '12px',
  md: '16px',
  lg: '24px',
  xl: '32px',
  xxl: '48px',
} as const

export const FONT_SIZE = {
  xs: '12px',
  sm: '13px',
  base: '14px',
  md: '15px',
  lg: '16px',
  xl: '20px',
  xxl: '24px',
  display: '32px',
} as const

export const LINE_HEIGHT = {
  tight: 1.25,
  base: 1.5,
  relaxed: 1.7,
} as const

/** 字体栈：系统优先 + 中文回退。不引入第三方字体，避免首屏等待与授权问题 */
export const FONT_STACK = [
  '-apple-system',
  'BlinkMacSystemFont',
  '"Segoe UI"',
  '"PingFang SC"',
  '"Hiragino Sans GB"',
  '"Microsoft YaHei"',
  '"Noto Sans SC"',
  '"Source Han Sans SC"',
  '"WenQuanYi Micro Hei"',
  'sans-serif',
].join(', ')

/** 数字等宽：金额、数量、编号列用，避免抖动 */
export const FONT_STACK_MONO = [
  '"SF Mono"',
  '"JetBrains Mono"',
  'Menlo',
  'Consolas',
  'monospace',
].join(', ')

// ============================================================
// 六、布局断点（宽屏优先）
// ============================================================

export const BREAKPOINT = {
  /** 宽屏：侧栏固定 220，表格全列 */
  wide: 1920,
  /** 标准：侧栏可折叠 */
  desktop: 1440,
  /** 小屏笔记本：侧栏图标态 64 */
  laptop: 1024,
  /** 平板：侧栏抽屉，内容单列 */
  tablet: 768,
  /** 手机 */
  mobile: 375,
} as const

export const LAYOUT = {
  /** 顶栏高度 */
  headerHeight: 56,
  /** 侧栏展开宽度 */
  siderWidth: 220,
  /** 侧栏折叠宽度 */
  siderCollapsedWidth: 64,
  /** 内容区最大宽度（超宽屏时居中，避免行长过长） */
  contentMaxWidth: 1600,
  /** 页面内边距 */
  pagePadding: 24,
} as const

// ============================================================
// 七、动效（尊重 prefers-reduced-motion）
// ============================================================

export const MOTION = {
  fast: '150ms',
  base: '200ms',
  slow: '300ms',
  /** 缓动曲线：进出都自然 */
  easing: 'cubic-bezier(0.4, 0, 0.2, 1)',
} as const

// ============================================================
// 八、四套行业主题（只覆盖 brand-*，语义色不变）
// ============================================================

export interface BrandColors {
  primary: string
  primaryEnd: string
  accent: string
}

export const THEMES: Record<string, { name: string; colors: BrandColors }> = {
  default: {
    name: '智能空间靛蓝',
    colors: { primary: '#4F46E5', primaryEnd: '#6D3BEF', accent: '#0FB5A5' },
  },
  catering: {
    name: '餐饮暖橙',
    colors: { primary: '#EA580C', primaryEnd: '#F97316', accent: '#0FB5A5' },
  },
  wellness: {
    name: '康养青绿',
    colors: { primary: '#0D9488', primaryEnd: '#14B8A6', accent: '#F59E0B' },
  },
  hotel: {
    name: '酒店深金',
    colors: { primary: '#B45309', primaryEnd: '#D97706', accent: '#0FB5A5' },
  },
} as const

export type ThemeCode = keyof typeof THEMES
