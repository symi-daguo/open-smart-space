/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 室内装修质感：地面「按真实砖/板尺寸出几何」。
 *
 * <p>为什么单独一个文件：Iso3DStage.vue 已经 3300 行，铺装排布是一段纯数学
 * （算每块砖的中心与色差），与场景装配没有耦合。放这里可以脱开 WebGL 单测
 * （块数应当 ≈ 房间面积 / 单块面积），2D 平面图/演示册也能复用。
 *
 * <p>历史上这里曾是「一张 256×256 程序纹理按房间尺寸拉伸到整间房」。
 * 贴图本身不糊，问题在**尺寸会漂** —— 1.08m 一循环的贴图铺 3m 房间是 2.8 次、
 * 铺 9m 客厅是 8.3 次，砖缝/板宽跟着房间变大变小，客户一眼看出「不是按我家尺寸做的」。
 * 现在砖缝是几何留出来的：1 块砖永远是 600mm，不管房间多大。
 */

export type FloorKind = 'wood' | 'tile'

/**
 * 房间用途 → 地面材质。
 *
 * <p>厨卫阳台必须瓷砖：这些空间有水，木地板在现实里不会这么做，
 * 客户一眼就能看出「这不是装修公司给的图」。其余（卧室/客厅/书房/走廊）走木地板。
 */
const TILE_ROOM = /厨|卫|浴|厕|阳台|洗衣|家政|设备间|水吧/
export const floorKindOf = (name: unknown): FloorKind =>
  TILE_ROOM.test(String(name || '')) ? 'tile' : 'wood'

/**
 * 是否「没有真实户型底图」的方案。
 *
 * <p>有底图的方案（大锅小区那种 webp 平面图）必须保留原来的 5% 透明染色 ——
 * 底图上已经有地面/家具/墙线，再糊一层木纹会把客户自己的户型图盖掉。
 * 只有设计器导入（designer-import://placeholder）或压根没图的方案，才需要程序化地面。
 */
export const isTexturelessPlan = (fp: any): boolean => {
  const u = String(fp?.imageUrl || '').trim()
  if (!u) return true
  return /^designer-import:\/\//i.test(u)
}

/**
 * 真实铺装尺寸（米）。
 *
 * <p>后来从「一张贴图拉伸整间房」改成「按真实尺寸出几何」：
 * 贴图拉伸的问题不是分辨率不够，而是**砖缝宽度随房间尺寸被缩放**——
 * 3m 的房间和 8m 的房间砖缝一样粗，木地板板宽也从 180mm 缩成 90mm 或涨到 300mm，
 * 客户一眼就能看出「这不是按我家尺寸做的」。几何铺装后 1 块砖永远是 600mm。
 */
export const TILE_SIZE_M = 0.6
export const PLANK_W_M = 0.18
export const PLANK_L_M = 1.2

/**
 * 铺缝宽度（米）。
 *
 * <p>真实工地：瓷砖 2mm、木地板 3mm 的伸缩缝。但本工程的比例尺是 119px/m，
 * 正交相机下一整户只有约 900px 宽 —— 2mm 折合 0.14px，等于没有。
 * 所以按「视觉可读」而非「工地可施工」取值：瓷砖 8mm、木地板 4mm，
 * 折合 0.5~1px，正好是一条能看出来的缝而不会变成黑格子。
 */
const TILE_GAP_M = 0.008
const PLANK_GAP_M = 0.004

/**
 * 瓷砖缝隙底色：中性灰，比砖面暗一档才看得出「一块一块」。
 * 木地板不用这个色（浅灰缝夹在木板之间像白胶条），Iso3DStage 里给木地板换了深棕
 * #7E6547 —— 两边都写进顶点色，所以 8 间房的缝隙底仍能合并成 1 个 Mesh。
 */
export const FLOOR_GROUT_HEX = 0xc8c2b8

/** 砖面/板面基色：瓷砖偏冷的白，木地板偏暖（两者都被 ±1.5% 抖动打散） */
export const FLOOR_TILE_HEX = 0xe9e5dd
export const FLOOR_PLANK_HEX = 0xc9a87c
const TILE_BASE_HEX = FLOOR_TILE_HEX
const PLANK_BASE_HEX = FLOOR_PLANK_HEX

/**
 * 单间房允许的最大铺装块数。
 *
 * <p>90 ㎡ 的房子实测 373 块；超过 1200 块只有两种可能：房子确实很大（别墅），
 * 或者 scaleRatio 脏数据把面积算大了。两种情况都不该硬铺 —— 弱 GPU 上多出来的
 * 是几万次实例矩阵运算却不增加任何观感，退回「整块纯色地面」更稳。
 */
export const TILE_MAX_INSTANCES = 1200

/** 固定种子的伪随机：同一版纹理每次生成完全一致，避免刷新两次地面花纹不一样 */
const mulberry32 = (seed: number) => () => {
  seed |= 0
  seed = (seed + 0x6d2b79f5) | 0
  let t = Math.imul(seed ^ (seed >>> 15), 1 | seed)
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296
}

/**
 * 一间房的地面铺装排布（不是几何体，只是每个实例的位置与颜色）。
 *
 * <p>为什么返回数据而不是直接返回 InstancedMesh：本文件不静态依赖 three
 * （three 是动态 import 的），而且「铺多少块、每块什么颜色」是纯数学，
 * 放在这里可以脱开 WebGL 单独校验（块数 ≈ 面积 / 单块面积）。
 */
export interface FloorTileLayout {
  kind: FloorKind
  /** 单块砖/板的世界尺寸（已扣掉缝宽） */
  tileW: number
  tileH: number
  /** 实例中心，shape 坐标（world x = x，world z = -y），[x0,y0,x1,y1,…] */
  centers: Float32Array
  /** 逐块颜色，线性空间，直接喂 instanceColor，[r,g,b,…] */
  colors: Float32Array
  count: number
}

/**
 * 点是否在多边形内（射线交叉法，奇偶规则）。
 *
 * <p>为什么不用 `THREE.Shape.containsPoint`：three 的 Shape 没有这个方法
 * （实测运行时报 `containsPoint is not a function`），而 raycast 每块砖一次太慢。
 * 这里是一次 O(边数) 的纯数学判断，600 块砖 × 10 条边 = 6000 次浮点运算，可忽略。
 */
const insidePolygon = (pts: Array<{ x: number; y: number }>, x: number, y: number) => {
  let inside = false
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const xi = pts[i].x
    const yi = pts[i].y
    const xj = pts[j].x
    const yj = pts[j].y
    if (yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi) inside = !inside
  }
  return inside
}

/**
 * 一块砖「算不算铺得下」：9 点采样，≥5 点在多边形内就铺。
 *
 * <p>为什么不是「砖心在内才铺」：只判砖心会在异形房间（L 形主卧、带垛子的阳台）
 * 沿边整排漏铺 —— 实测主卧 93%、阳台 84% 覆盖率，漏的那条宽达一块砖（600mm），
 * 看起来就是「地上缺了几块砖」。
 * 为什么也不是「四点全在内」：那样每间房四周都留半块砖的空带，同样难看。
 * 5/9 采样等于「这块砖以多数面积落在房间里」，与真实瓦工切砖的判断一致，
 * 溢出部分本来就被墙（半透明、不写深度）压住。
 */
const cellInside = (
  pts: Array<{ x: number; y: number }>,
  u: number,
  v: number,
  hu: number,
  hv: number
) => {
  let hit = 0
  for (let i = -1; i <= 1; i++) {
    for (let j = -1; j <= 1; j++) {
      if (insidePolygon(pts, u + i * hu, v + j * hv)) hit++
    }
  }
  return hit >= 5
}

/**
 * 按真实砖/板尺寸生成一屋的铺装排布。
 *
 * <p>错缝：奇数行沿长边偏移半块 —— 通铺不齐缝，这正是「真石材」与「一张贴图」的区别。
 * <p>取舍：只保留「多数面积落在多边形内」的块（9 点采样，不用 raycast）。
 * 边缘因此可能有半块压在墙下 —— 现实里瓷砖本来就是铺到墙下再被墙压住的，
 * 墙体（半透明 + 不写深度）会把这一圈盖掉，观感反而更真。
 *
 * @param pts  房间多边形，shape 坐标（Iso3DStage 里 `new THREE.Vector2(px-cx, -(py-cy))`）
 * @param ppm  每米世界单位（scaleRatio）
 * @param seed 同一房间每次重建成同一个花色（0 = 用面积当种子）
 */
export const buildFloorTiles = (
  THREE: any,
  pts: Array<{ x: number; y: number }>,
  kind: FloorKind,
  ppm: number,
  seed = 0
): FloorTileLayout | null => {
  if (!THREE || pts.length < 3 || !(ppm > 0)) return null
  let minX = Infinity
  let maxX = -Infinity
  let minY = Infinity
  let maxY = -Infinity
  for (const p of pts) {
    if (p.x < minX) minX = p.x
    if (p.x > maxX) maxX = p.x
    if (p.y < minY) minY = p.y
    if (p.y > maxY) maxY = p.y
  }
  const bw = maxX - minX
  const bh = maxY - minY
  if (!(bw > 0) || !(bh > 0)) return null

  /*
   * 木地板按房间长边铺：长边 ≥ 短边 × 1.3 才「沿长边」。
   * 接近方正（1.0~1.3 倍）的客卧横竖观感一样，统一沿 x —— 同一份数据换台机器
   * 不该出现换方向的情况。
   */
  const alongX = kind === 'wood' ? bh < bw * 1.3 : true
  const longM = kind === 'wood' ? PLANK_L_M : TILE_SIZE_M
  const shortM = kind === 'wood' ? PLANK_W_M : TILE_SIZE_M
  const tu = (alongX ? longM : shortM) * ppm
  const tv = (alongX ? shortM : longM) * ppm
  const gap = (kind === 'wood' ? PLANK_GAP_M : TILE_GAP_M) * ppm

  const base = new THREE.Color(kind === 'wood' ? PLANK_BASE_HEX : TILE_BASE_HEX)
  const col = new THREE.Color()
  const rand = mulberry32(seed || Math.round((bw * bh) / 1000) + 20261125)

  const CAP = 6000 // 安全阀：异常数据（比例尺错成 1px/m）时不要铺出几十万块
  const cx: number[] = []
  const cy: number[] = []
  const r: number[] = []
  const g: number[] = []
  const b: number[] = []
  let row = 0
  for (let v = minY + tv / 2; v < maxY + tv / 2 && cx.length < CAP; v += tv, row++) {
    // 错缝：奇数行偏移半块，两端各多铺一列把错开的缺口补齐
    const shift = row % 2 ? tu / 2 : 0
    for (let u = minX + tu / 2 - shift; u < maxX + tu / 2 && cx.length < CAP; u += tu) {
      if (!cellInside(pts, u, v, tu / 2, tv / 2)) continue
      cx.push(u)
      cy.push(v)
      /*
       * ±1.5% 明度抖动 + ±0.6% 通道抖动：纯色的一整片砖在 PBR 下像打印出来的
       * 塑料贴纸，真实石材每块的杂质和烧成色差完全不同。
       */
      const l = 1 + (rand() - 0.5) * 0.03
      col.copy(base)
      col.setRGB(
        Math.min(1, Math.max(0, col.r * l * (1 + (rand() - 0.5) * 0.012))),
        Math.min(1, Math.max(0, col.g * l * (1 + (rand() - 0.5) * 0.012))),
        Math.min(1, Math.max(0, col.b * l * (1 + (rand() - 0.5) * 0.012)))
      )
      r.push(col.r)
      g.push(col.g)
      b.push(col.b)
    }
  }
  const count = cx.length
  if (!count) return null

  const centers = new Float32Array(count * 2)
  const colors = new Float32Array(count * 3)
  for (let i = 0; i < count; i++) {
    centers[i * 2] = cx[i]
    centers[i * 2 + 1] = cy[i]
    colors[i * 3] = r[i]
    colors[i * 3 + 1] = g[i]
    colors[i * 3 + 2] = b[i]
  }
  return {
    kind,
    tileW: Math.max(0.4, tu - gap),
    tileH: Math.max(0.4, tv - gap),
    centers,
    colors,
    count
  }
}
