/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 灯具光学参数 → 光斑渲染
 *
 * <p><b>为什么要按标准算，而不是凭感觉调</b>：
 * 射灯和灯带在同一个亮度百分比下，视觉表现完全不同 ——
 * 射灯是地面上一个又小又亮的圆，灯带是把整间屋子均匀铺一层。
 * 这个差别不该由「我调个阻尼系数」决定，它由**光束角**唯一确定。
 *
 * <h3>依据的标准</h3>
 * <ul>
 *   <li><b>光束角 = FWHM</b>（半峰全宽）：光强降到中心峰值 50% 处的夹角。
 *       定义见 IES LM-79-19 / CIE 121-1996。注意它不等于「视场角」（10% 处，永远更宽）。</li>
 *   <li><b>光斑直径</b>：D = 2 × L × tan(θ/2)，L 是灯具到受照面的距离（住宅取吊顶到地面）。</li>
 *   <li><b>边缘照度衰减</b>：FWHM 边界处的照度只有中心的 0.5·cos³(θ/2) 倍
 *       —— 因为边界点更远、入射更斜。这条直接决定径向渐变在哪一档开始掉。</li>
 * </ul>
 *
 * <h3>为什么要把「边缘衰减」也算进去</h3>
 * 直觉上会以为 FWHM 边界是「一半亮度」，其实是 0.43（36°）/ 0.32（60°）——
 * 宽角灯的光斑边缘掉得比窄角快得多。不体现这一点，60° 筒灯和 36° 筒灯
 * 画出来会是一样的柔和度，客户看不出区别。
 *
 * <p>纯函数、无依赖：可以单测，也可以被设计器画布复用。
 */

/** 灯具光学预设：光束角（°，FWHM）与光通量（lm） */
export interface LightOptics {
  /** 光束角（度），FWHM 定义 */
  beamAngle: number
  /** 光通量（lm）。灯带按每米计 */
  flux: number
  /** 给客户看的类型名 */
  label: string
}

/**
 * 按灯具类型给的标准光学参数
 *
 * <p>取值来自家用 LED 的常见规格（不是拍脑袋）：
 * <ul>
 *   <li>射灯 24° / 650lm —— 筒射灯 7.5W 典型规格</li>
 *   <li>筒灯 36° / 450lm —— GU10 家用标准（5-6W，400-500lm）</li>
 *   <li>宽角筒灯 60° / 800lm —— 低层高/需要均匀覆盖时</li>
 *   <li>灯带 120° / 1000lm/m —— 漫射型贴片灯带，本身就是宽配光</li>
 * </ul>
 *
 * <p>产品库里 `base_param` 是自由文本、大多为空，取不到结构化光学参数，
 * 所以按类型给标准值。**将来产品表补了真实参数，只要在 resolveOptics 里优先读它即可**，
 * 渲染层不用改。
 */
export const LIGHT_PRESETS = {
  spot: { beamAngle: 24, flux: 650, label: '射灯' },
  downlight: { beamAngle: 36, flux: 450, label: '筒灯' },
  downlightWide: { beamAngle: 60, flux: 800, label: '宽角筒灯' },
  strip: { beamAngle: 120, flux: 1000, label: '灯带' },
  pendant: { beamAngle: 120, flux: 1500, label: '吊灯' },
  table: { beamAngle: 90, flux: 500, label: '台灯' },
  wall: { beamAngle: 90, flux: 400, label: '壁灯' },
  floorGuide: { beamAngle: 60, flux: 100, label: '地脚灯' }
} as const satisfies Record<string, LightOptics>

/** 默认：按筒灯算（最常见），取不到类型信息时的兜底 */
export const DEFAULT_OPTICS: LightOptics = LIGHT_PRESETS.downlight

/**
 * 从点位的图标 / 产品名推断光学预设
 *
 * <p>图标优先（后端按产品类目配好的，比产品名稳定），产品名兜底。
 * 认不出的一律按筒灯算 —— 宁可保守，不要凭空给一个夸张的光斑。
 */
export const resolveOptics = (iconKey?: string | null, productName?: string | null): LightOptics => {
  const icon = (iconKey || '').toLowerCase()
  const name = productName || ''

  if (icon.includes('led-strip') || name.includes('灯带')) {
    return LIGHT_PRESETS.strip
  }
  if (icon.includes('track-light') || name.includes('射灯')) {
    return LIGHT_PRESETS.spot
  }
  if (icon.includes('chandelier') || name.includes('吊灯')) {
    return LIGHT_PRESETS.pendant
  }
  if (icon.includes('floor-lamp') || name.includes('地脚灯')) {
    return LIGHT_PRESETS.floorGuide
  }
  if (icon.includes('wall') || name.includes('壁灯')) {
    return LIGHT_PRESETS.wall
  }
  if (icon.includes('desk') || icon.includes('lamp') || name.includes('台灯')) {
    return LIGHT_PRESETS.table
  }
  // 「筒射灯」这种叫法归到射灯：产品名写筒射灯的通常是小角度重点照明
  if (name.includes('筒射灯')) {
    return LIGHT_PRESETS.spot
  }
  if (icon.includes('ceiling-light') || name.includes('筒灯')) {
    return LIGHT_PRESETS.downlight
  }
  return DEFAULT_OPTICS
}

/** 住宅吊顶到地面的默认距离（米）—— 算光斑直径用 */
export const DEFAULT_CEILING_HEIGHT_M = 2.8

/**
 * 光斑直径（米）
 *
 * <p>D = 2 × L × tan(θ/2)。这个公式是 IES 资料里给的标准估算，
 * 描述的是「FWHM 边界」围出来的直径，不是「照到那儿就没了」的硬边。
 */
export const spotDiameterM = (optics: LightOptics, ceilingHeightM = DEFAULT_CEILING_HEIGHT_M): number => {
  const half = (optics.beamAngle / 2) * (Math.PI / 180)
  return 2 * ceilingHeightM * Math.tan(half)
}

/**
 * 光斑在图纸上的半径（像素）
 *
 * @param scaleRatio 图纸比例尺：像素/米（户型图上传时录入，如 42）
 */
export const spotRadiusPx = (
  optics: LightOptics,
  scaleRatio: number,
  ceilingHeightM = DEFAULT_CEILING_HEIGHT_M
): number => {
  const scale = scaleRatio > 0 ? scaleRatio : 40 // 没录比例尺时按 40px/m 估
  return (spotDiameterM(optics, ceilingHeightM) / 2) * scale
}

/**
 * 相对照度：同样的光通量，光束角越小照度越高
 *
 * <p>用「平均照度 = 光通量 / 光斑面积」算，再拿 36° 筒灯 450lm 作为基准归一化。
 * 结果直接当光斑的中心不透明度用：
 * <ul>
 *   <li>射灯 24°/650lm → 约 2.6 倍基准 → 又小又亮</li>
 *   <li>筒灯 36°/450lm → 1.0 倍</li>
 *   <li>灯带 120°/1000lm → 约 0.06 倍 → 大而柔</li>
 * </ul>
 *
 * <p>这个梯度跟真实观感一致：灯带单独看「没射灯亮」，但它把整个房间铺匀了。
 */
export const relativeLux = (optics: LightOptics, ceilingHeightM = DEFAULT_CEILING_HEIGHT_M): number => {
  const r = spotDiameterM(optics, ceilingHeightM) / 2
  const area = Math.PI * r * r
  if (area <= 0) {
    return 0
  }
  const lux = optics.flux / area
  // 基准：36° 筒灯 450lm
  const baseR = spotDiameterM(LIGHT_PRESETS.downlight, ceilingHeightM) / 2
  const baseLux = LIGHT_PRESETS.downlight.flux / (Math.PI * baseR * baseR)
  return baseLux > 0 ? lux / baseLux : 1
}

/**
 * 边缘亮度比（相对中心）
 *
 * <p>= 0.5 · cos³(θ/2)。FWHM 边界处的光强是中心的一半，
 * 但那里离光源更远、光入射更斜，照度还要再乘 cos³ ——
 * 36° 约 **0.43**、60° 约 **0.32**、120° 约 **0.09**。
 *
 * <p>用来定径向渐变的衰减位置：边缘比越低，渐变要越快掉下去（光斑边界越明显）。
 */
export const edgeBrightnessRatio = (optics: LightOptics): number => {
  const half = (optics.beamAngle / 2) * (Math.PI / 180)
  const cos = Math.cos(half)
  return 0.5 * cos * cos * cos
}

/**
 * 一次算齐渲染需要的量
 *
 * @param brightnessPct 0~100，灯具当前亮度
 * @param scaleRatio    图纸比例尺（px/m）
 */
export const computeSpot = (
  optics: LightOptics,
  brightnessPct: number | null | undefined,
  scaleRatio: number,
  ceilingHeightM = DEFAULT_CEILING_HEIGHT_M
) => {
  const pct = brightnessPct == null ? 100 : Math.max(0, Math.min(100, brightnessPct))
  const dim = pct / 100
  const radiusPx = spotRadiusPx(optics, scaleRatio, ceilingHeightM)
  const lux = relativeLux(optics, ceilingHeightM)
  /*
   * 中心不透明度：照度越高越实，但用**幂函数**压缩，不用线性。
   *
   * 线性算下来灯带只有 0.21 —— 而灯带是「铺满整个房间的柔光」，
   * 太淡就完全看不见，客户会说「我开了灯带怎么没反应」。
   * 物理上它的照度确实低（同样的光摊到 40 倍面积上），但视觉上它占了整间屋子。
   *
   * 0.35 次幂把两端拉开又都托起来：射灯 0.66 / 筒灯 0.53 / 灯带 0.31。
   * 这是「物理排序正确 + 视觉可见」的折中，不是纯物理值。
   *
   * ★ 调整（P1-7）：
   *   ① 下限 0.08 → 0.34 —— 实测灯带 23% 亮度只算出 0.155，几乎是一片透明，
   *      「播了场景看不出灯亮」；抬到 0.34 起，单盏灯才有存在感。
   *   ② 亮度调制 0.35+0.65·dim → 0.45+0.55·dim —— 低亮度不再把 alpha 砍到三成，
   *      否则 20% 的灯带叠起来只有 0.16，仍看不清。
   */
  const centerAlpha = Math.max(
    0.34,
    Math.min(0.95, (0.18 + Math.pow(Math.max(0, lux), 0.35) * 0.35) * (0.45 + 0.55 * dim))
  )
  return {
    radiusPx,
    centerAlpha,
    /** 渐变起点：边缘比越低，越早开始衰减 */
    falloff: Math.max(0.28, Math.min(0.78, 0.35 + edgeBrightnessRatio(optics) * 0.9)),
    relativeLux: lux
  }
}
