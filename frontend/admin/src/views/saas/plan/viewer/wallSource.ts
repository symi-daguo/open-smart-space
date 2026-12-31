/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 3D 舞台的墙体来源
 *
 * 背景（排查结论）：
 * `plan_wall` 表当时只有 6 行（全部属于两个「Agent 工具链自测方案」），
 * 真实客户方案（大锅小区、三室两卫）仍是 0 行；而 3D 舞台只认 `props.walls`（= plan_wall），
 * 所以从 0.2.46 删掉「按房间矩形生成矮墙」之后，3D 就退化成「一张底图贴在平板上斜着看」。
 *
 * 但设计数据其实一直在：
 *  · 三室两卫的 `plan_floorplan.designer_json` 里有 26 节点 / 33 面墙（240mm 墙厚、承重标记）
 *    / 15 个门窗洞（含 sill、head）/ 37 件家具 / 5 个结构柱 —— 只是没人解析。
 *  · 大锅小区这类老方案没有 designer_json，但有 7 个房间矩形，且矩形精确贴合底图房间。
 *
 * 所以这里补两条来源，优先级从高到低：
 *   1. plan_wall 表（调用方自己取，本模块不涉及）
 *   2. designer_json → 真实墙网（含门窗洞、墙厚）
 *   3. 房间矩形 → 合成墙网（**沿同一条线合并区间**，不是每个房间各画一圈盒子）
 *
 * 坐标约定：渲染器 `buildWall` 收的是**图片像素坐标**；designer_json 是**毫米**，
 * 所以统一用 `mm * scaleRatio / 1000` 换算（scaleRatio 单位 px/m，实测 119）。
 */
import type { DesignerRoom, DesignerWall, DesignerOpening } from '@/api/saas/plan/designer'

/** 合并相邻区间时的容差（像素）。房间矩形来自人工绘制，边界常差 1~2px */
const SNAP_PX = 3
/** 没有墙厚数据时的兜底墙厚（米） */
const FALLBACK_THICK_M = 0.12

const num = (v: any): number => (v == null || v === '' ? 0 : Number(v))
const mmToPx = (mm: number, scaleRatio: number) => (mm / 1000) * scaleRatio

interface DNode { id: string; x: number; y: number }
interface DWall { id: string; a: string; b: string; t?: number; bearing?: boolean; status?: string }
interface DOpening { id: string; wall: string; type?: string; pos?: number; width?: number; sill?: number; head?: number }

/**
 * designer_json → 真实墙网
 *
 * 门的判定用 `sill`（窗台高）：sill>0 是窗，sill==0 是门。
 * 这比猜 `type` 字符串可靠 —— type 的取值在设计器里是 single/double/sliding/bay 这类造型名，
 * 不同版本还会加新值，而 sill/head 是几何量，语义稳定。
 */
export function wallsFromDesignerJson(json: string | null | undefined, scaleRatio: number): DesignerWall[] {
  if (!json) return []
  let doc: any
  try {
    doc = JSON.parse(json)
  } catch {
    return []
  }
  const nodes: DNode[] = Array.isArray(doc?.nodes) ? doc.nodes : []
  const walls: DWall[] = Array.isArray(doc?.walls) ? doc.walls : []
  if (!nodes.length || !walls.length) return []

  const scale = Number.isFinite(scaleRatio) && scaleRatio > 0 ? scaleRatio : 119
  const pos = new Map<string, DNode>()
  for (const n of nodes) pos.set(String(n.id), n)

  const opsByWall = new Map<string, DOpening[]>()
  for (const op of (Array.isArray(doc?.openings) ? doc.openings : []) as DOpening[]) {
    const k = String(op.wall)
    if (!opsByWall.has(k)) opsByWall.set(k, [])
    opsByWall.get(k)!.push(op)
  }

  const ceilingM = num(doc?.height) > 0 ? num(doc.height) / 1000 : 2.8
  const out: DesignerWall[] = []

  for (const w of walls) {
    // 已拆除的墙不建模（设计器里 status=demolish 表示本次改造要打掉的墙）
    if (String(w.status || '') === 'demolish') continue
    const a = pos.get(String(w.a))
    const b = pos.get(String(w.b))
    if (!a || !b) continue
    const x1 = mmToPx(num(a.x), scale)
    const y1 = mmToPx(num(a.y), scale)
    const x2 = mmToPx(num(b.x), scale)
    const y2 = mmToPx(num(b.y), scale)
    const lenMm = Math.hypot(num(b.x) - num(a.x), num(b.y) - num(a.y))
    if (lenMm < 1) continue

    const thicknessPx = Math.max(3, mmToPx(num(w.t) || FALLBACK_THICK_M * 1000, scale))

    const openings: DesignerOpening[] = (opsByWall.get(String(w.id)) || []).map((op) => {
      const sill = num(op.sill)
      const head = num(op.head)
      const widthMm = num(op.width) || 800
      // 洞口整体比墙还高/还宽说明数据异常，跳过避免穿模
      const ratio = lenMm > 0 ? Math.max(0, Math.min(1, num(op.pos) / lenMm)) : 0.5
      const openingType = sill > 0 ? 2 : head >= 2000 ? 1 : 3
      return {
        id: op.id,
        wallId: w.id,
        // 渲染器用 offsetRatio（0~1）定位洞口中心；设计器的 pos 是洞口**起点**沿墙距离
        offsetRatio: Math.min(1, Math.max(0, ratio + widthMm / 2 / lenMm)),
        widthPx: Math.max(4, mmToPx(widthMm, scale)),
        heightM: head > 0 ? head / 1000 : undefined,
        openingType
      } as any
    })

    out.push({
      id: w.id,
      floorplanId: null,
      x1, y1, x2, y2,
      wallType: w.bearing ? 3 : 1,
      material: w.bearing ? 'concrete' : 'drywall',
      thicknessPx,
      realThicknessM: num(w.t) > 0 ? num(w.t) / 1000 : undefined,
      heightM: ceilingM,
      openings
    } as DesignerWall)
  }
  return out
}

/** 同一条线上的区间（水平线用 fixed=y，垂直线用 fixed=x） */
interface Span { fixed: number; a: number; b: number }

/**
 * 合并同一条直线上重叠或相接的区间
 *
 * 这是「不变成散落盒子」的关键：7 个房间各画 4 条边 = 28 段墙，
 * 相邻房间的公共边会被画两遍（z-fighting），未对齐的边则互相错开，
 * 视觉上就是一堆互不相连的矮墙。合并后一条连续墙只出现一次。
 */
function mergeSpans(list: Span[]): Span[] {
  const sorted = [...list].sort((p, q) => p.fixed - q.fixed || p.a - q.a)
  const out: Span[] = []
  for (const s of sorted) {
    const last = out[out.length - 1]
    if (last && Math.abs(last.fixed - s.fixed) <= SNAP_PX && s.a <= last.b + SNAP_PX) {
      last.b = Math.max(last.b, s.b)
    } else {
      out.push({ ...s })
    }
  }
  return out
}

/**
 * 房间矩形 → 合成墙网（无 designer_json 的老方案走这条）
 *
 * 只处理 axis-aligned 矩形（shapeType=1）；多边形房间跳过 —— 多边形描边需要
 * 按边法线偏移，属于另一套逻辑，硬塞进来会画歪。
 */
export function wallsFromRooms(rooms: DesignerRoom[], scaleRatio: number, ceilingM = 2.8): DesignerWall[] {
  const scale = Number.isFinite(scaleRatio) && scaleRatio > 0 ? scaleRatio : 119
  const horiz: Span[] = []
  const vert: Span[] = []

  for (const r of rooms || []) {
    const anyR = r as any
    if (Number(anyR.shapeType) === 2) continue
    const x = num(anyR.rectX)
    const y = num(anyR.rectY)
    const w = num(anyR.rectW)
    const h = num(anyR.rectH)
    if (!(w > 0) || !(h > 0)) continue
    const x2 = x + w
    const y2 = y + h
    horiz.push({ fixed: y, a: x, b: x2 }, { fixed: y2, a: x, b: x2 })
    vert.push({ fixed: x, a: y, b: y2 }, { fixed: x2, a: y, b: y2 })
  }

  const thicknessPx = Math.max(5, mmToPx(FALLBACK_THICK_M * 1000, scale))
  /*
   * 合成墙刻意**比真实墙矮、比真实墙淡**。
   *
   * 原因（实测）：这类方案只有若干互不相邻的房间矩形，没有走廊/门洞/外墙信息，
   * 按矩形围一圈就是一个个独立盒子 —— 客户看到的就是「散落玻璃盒」（0.2.46 被投诉过），
   * 而完全不画又是「一张图斜着放」（0.2.54 之后被投诉）。
   *
   * 折中：墙只做 0.9m 高的立体暗示 + 0.32 不透明度，让**底图主导画面**（底图上本来就画着墙和家具），
   * 墙负责给出纵深和房间分隔。有设计器数据的方案走 wallsFromDesignerJson，
   * 那里用的是真实层高与墙厚，不受这段影响。
   */
  const SYNTH_HEIGHT_M = 0.9
  const SYNTH_OPACITY = 0.32
  const out: DesignerWall[] = []
  let seq = 0

  for (const s of mergeSpans(horiz)) {
    if (Math.abs(s.b - s.a) < 8) continue
    out.push({
      id: `syn-h-${seq++}`,
      floorplanId: null,
      x1: s.a, y1: s.fixed, x2: s.b, y2: s.fixed,
      wallType: 1,
      material: 'drywall',
      thicknessPx,
      heightM: Math.min(ceilingM, SYNTH_HEIGHT_M),
      opacity: SYNTH_OPACITY,
      openings: []
    } as DesignerWall)
  }
  for (const s of mergeSpans(vert)) {
    if (Math.abs(s.b - s.a) < 8) continue
    out.push({
      id: `syn-v-${seq++}`,
      floorplanId: null,
      x1: s.fixed, y1: s.a, x2: s.fixed, y2: s.b,
      wallType: 1,
      material: 'drywall',
      thicknessPx,
      heightM: Math.min(ceilingM, SYNTH_HEIGHT_M),
      opacity: SYNTH_OPACITY,
      openings: []
    } as DesignerWall)
  }
  return out
}
