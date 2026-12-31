/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 能力分档（L0–L3）：同一套代码，运行时决定用哪一档，而不是「有 WebGL 就硬上 three.js」。
 *
 * 为什么不用文档里那套静态判据（评审结论）：
 *  1) `WEBGL_debug_renderer_info` 在 Safari 被禁用、返回 null。若用「renderer 为空」判 L0，
 *     一台 WebGL 完全正常的 iPad 会连 3D 按钮都看不到。**L0 只能以「拿不到 gl context」为准。**
 *  2) `navigator.deviceMemory` 是非标准 API（MDN: not Baseline / non-standard），
 *     Safari 与 Firefox 都不支持。`?? 4` 会把 iPad 永远钉在 L1，而 iPad 恰恰是该上 L2 的设备。
 *     → 缺失时记为 0（未知），不当作低配。
 *  3) `hardwareConcurrency` 在 iOS 上被限制返回小值，同样不能单独作为高档依据。
 * 所以：静态指纹只用来「挡住明显低配」（软渲染 / 极低核数内存），
 * 高档位还要靠 `probeFps` 用真实渲染帧率确认，低了自动降档。
 */

export type Tier = 'L0' | 'L1' | 'L2' | 'L3'
/** 画质：只影响像素比与抗锯齿。阴影未启用（4C4G 云 + N100 场景不值得为它多付 GPU） */
export type Quality = 'low' | 'medium' | 'high'
export type TierSource = 'auto' | 'override' | 'perf'

export interface HardwareSignals {
  /** 能不能拿到 WebGL context —— 唯一可靠的 L0 判据 */
  hasWebGL: boolean
  webgl2: boolean
  /** 仅用于识别软渲染；Safari 上通常为空字符串 */
  renderer: string
  softGpu: boolean
  /** 0 = 浏览器没提供（Safari/Firefox 常见），不代表低配 */
  cores: number
  /** GB，0 = 未提供 */
  memoryGB: number
  /** 视口像素量（含 DPR），4K 双屏时用于主动降质 */
  pixels: number
}

export interface TierResult {
  tier: Tier
  quality: Quality
  source: TierSource
  reasons: string[]
  signals: HardwareSignals
}

export const OVERRIDE_KEY = 'oss-tier-override'

/*
 * 只认真正的软渲染实现。
 * 曾经加过 `angle \(google` —— 实测 `ANGLE (Google, Vulkan 1.1.0 (Mali-G72 MP3), Mali-G72)`
 * 是真实 GPU（ChromeOS 平板常见），会被误判成软渲染、白降到 L1、3D 按钮直接消失。
 */
const SOFT_GPU = /swiftshader|software|llvmpipe|basic render|mesa offscreen/i

export const TIER_LABEL: Record<Tier, string> = {
  L0: 'L0 静态（平面图）',
  L1: 'L1 轻量（斜视）',
  L2: 'L2 标准（3D）',
  L3: 'L3 增强（3D 高画质）'
}

/** 读硬件指纹。不要在这里做结论，只采集。 */
export function readSignals(): HardwareSignals {
  let hasWebGL = false
  let webgl2 = false
  let renderer = ''
  let probe: WebGLRenderingContext | null = null
  try {
    const c = document.createElement('canvas')
    const gl2 = c.getContext('webgl2') as WebGL2RenderingContext | null
    const gl = gl2 || (c.getContext('webgl') as WebGLRenderingContext | null)
    probe = gl
    hasWebGL = !!gl
    webgl2 = !!gl2
    if (gl) {
      const ext = gl.getExtension('WEBGL_debug_renderer_info')
      // Safari 不提供该扩展，这里为空是正常现象，不能据此判 L0
      renderer = ext ? String(gl.getParameter(ext.UNMASKED_RENDERER_WEBGL) || '') : ''
    }
  } catch {
    hasWebGL = false
  } finally {
    // 信号读完后必须回收探测用的 context，否则每次探测都永久占一个 WebGL 上下文
    try {
      probe?.getExtension('WEBGL_lose_context')?.loseContext()
    } catch {}
  }
  const coresRaw = Number(navigator.hardwareConcurrency)
  const memRaw = Number((navigator as any).deviceMemory)
  return {
    hasWebGL,
    webgl2,
    renderer,
    softGpu: !!renderer && SOFT_GPU.test(renderer),
    cores: Number.isFinite(coresRaw) && coresRaw > 0 ? coresRaw : 0,
    memoryGB: Number.isFinite(memRaw) && memRaw > 0 ? memRaw : 0,
    pixels: Math.round(window.innerWidth * window.innerHeight * (window.devicePixelRatio || 1) ** 2)
  }
}

export const qualityOf = (tier: Tier, pixels = 0): Quality => {
  // 大视口只压画质，不降能力档（4K 双屏时仍可用 3D，只是像素比降一档）
  if (tier === 'L3') return pixels > 4_000_000 ? 'medium' : 'high'
  return tier === 'L2' ? 'medium' : 'low'
}

/** 纯函数：静态指纹 → 档位。高档位只是「候选」，最终由 probeFps 确认。 */
export function tierFromSignals(s: HardwareSignals): { tier: Tier; reasons: string[] } {
  const reasons: string[] = []
  // 1) 没有 WebGL 才算 L0 —— 唯一硬条件
  if (!s.hasWebGL) {
    return { tier: 'L0', reasons: ['拿不到 WebGL context'] }
  }
  // 2) 只有 WebGL1：three r163+ 只创建 WebGL2 上下文（three.module.js 直接抛
  //    "Error creating WebGL context."），放行到 L2 会让用户点到 3D 后永久黑屏。
  if (!s.webgl2) {
    return { tier: 'L1', reasons: ['仅 WebGL1，three 需要 WebGL2'] }
  }
  // 3) 软渲染：能跑但一定卡，落 L1 走 CSS 3D
  if (s.softGpu) {
    return { tier: 'L1', reasons: [`软渲染 GPU：${s.renderer.slice(0, 40)}`] }
  }
  // 3) 明显低配：只有浏览器真的报了低值才降，缺值(0)不惩罚
  const lowCores = s.cores > 0 && s.cores <= 2
  const lowMem = s.memoryGB > 0 && s.memoryGB <= 2
  if (lowCores || lowMem) {
    reasons.push(`低配：${s.cores || '?'} 核 / ${s.memoryGB || '?'} GB`)
    return { tier: 'L1', reasons }
  }
  /*
   * 4K 级视口：只降画质，**不降档**。
   * 原来这里直接掉到 L1，而 1920×1080@150% 就有 4.67M 像素 —— 一大批常见办公本
   * 会被判成 L1、3D 按钮根本不渲染；阈值与实际渲染缓冲（画布只是舞台区域）也无关。
   */
  const hugeViewport = s.pixels > 4_000_000
  if (hugeViewport) reasons.push(`视口 ${(s.pixels / 1e6).toFixed(1)}M 像素，画质降一档`)

  // 5) 高档候选：优先信「浏览器明确报了大值」，其次信 Safari/iPad 这类「不报值但 GPU 通常够用」
  const strongCores = s.cores >= 8
  const strongMem = s.memoryGB >= 8
  const unknownButModern = s.cores === 0 || s.memoryGB === 0
  if (s.webgl2 && (strongCores || unknownButModern) && (strongMem || unknownButModern)) {
    if (strongCores || strongMem) {
      reasons.push(`${s.cores} 核 / ${s.memoryGB} GB`)
      return { tier: 'L3', reasons }
    }
    reasons.push('浏览器未提供硬件指纹，暂定 L2，由实测帧率确认')
    return { tier: 'L2', reasons }
  }
  reasons.push(`WebGL2=${s.webgl2} / ${s.cores || '?'} 核 / ${s.memoryGB || '?'} GB`)
  return { tier: 'L2', reasons }
}

export function getOverride(): Tier | '' {
  try {
    const v = (localStorage.getItem(OVERRIDE_KEY) || '').toUpperCase()
    return v === 'L0' || v === 'L1' || v === 'L2' || v === 'L3' ? (v as Tier) : ''
  } catch {
    return ''
  }
}

export function setOverride(v: Tier | '') {
  try {
    if (!v) localStorage.removeItem(OVERRIDE_KEY)
    else localStorage.setItem(OVERRIDE_KEY, v)
  } catch {
    /* 隐私模式下 localStorage 可能不可写，忽略即可 */
  }
}

/** 探测 + 手动覆盖合并。覆盖优先级最高，且不再自动降档。 */
export function resolveTier(): TierResult {
  const signals = readSignals()
  const detected = tierFromSignals(signals)
  const override = getOverride()
  if (override) {
    return {
      tier: override,
      quality: qualityOf(override, signals.pixels),
      source: 'override',
      reasons: [`手动指定 ${override}`],
      signals
    }
  }
  return {
    tier: detected.tier,
    quality: qualityOf(detected.tier, signals.pixels),
    source: 'auto',
    reasons: detected.reasons,
    signals
  }
}

/**
 * 按实测帧率降档。只降不升，避免抖动。
 * 阈值：L3 低于 40fps → L2；L2 低于 24fps → L1。
 */
export function downgradeByFps(current: Tier, fps: number): Tier | null {
  if (current === 'L3' && fps > 0 && fps < 40) return 'L2'
  if (current === 'L2' && fps > 0 && fps < 24) return 'L1'
  return null
}
