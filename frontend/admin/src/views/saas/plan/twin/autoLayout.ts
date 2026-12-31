/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 自动布置与风格识别
 *
 * 当方案没有导入家具 JSON（furniture_json）时，按房间名称与面积自动生成一套
 * 家居 / 办公家具布置，避免 3D 户型空无一物。办公风同时输出两部分：
 *  - officePlacements：CC0 办公家具套件（public/twin-models/office）的世界坐标摆放；
 *  - homeFurniture：程序化补充件（卫生间洁具、茶水间台面等），复用既有家具几何。
 *
 * 所有坐标：officePlacements 用世界坐标（米，原点在画面中心，+Z 朝屏幕下方）；
 * homeFurniture 沿用 furniture.ts 的毫米约定（x/y 为以画面左上角为原点的毫米，w/d/h 为毫米）。
 */
import type { OfficePlacement } from './officeKit'
import { roomPolygonPx } from './manifest'

export type PlanStyle = 'home' | 'office'

export type RoomKind =
  | 'living'
  | 'bedroom'
  | 'kitchen'
  | 'bath'
  | 'dining'
  | 'study'
  | 'balcony'
  | 'corridor'
  | 'open_office'
  | 'meeting'
  | 'manager'
  | 'reception'
  | 'pantry'
  | 'server'
  | 'lounge'
  | 'booth'
  | 'storage'
  | 'generic'

export interface RoomBox {
  id: string
  name: string
  kind: RoomKind
  minPxX: number
  maxPxX: number
  minPxY: number
  maxPxY: number
  cxPx: number
  cyPx: number
  /** 世界坐标（米） */
  cx: number
  cz: number
  w: number
  d: number
  area: number
}

export interface AutoFurniture {
  type: string
  name: string
  x: number
  y: number
  w: number
  d: number
  h: number
  rot: number
  color?: string
}

const OFFICE_ROOM_RE =
  /会议室|董事|洽谈|开放办公|办公区|工位|办公|经理|总监|老板|主管|前台|接待|大堂|展厅|茶水|咖啡|水吧|电话间|专注|静音|休闲|休息区|服务器|机房|弱电|储物|档案|走廊|走道|过道|lobby|reception|office|workstation|meeting|boardroom|pantry|booth|server|storage|corridor|lounge/i

/** 根据房间名识别功能类型（办公关键词优先，避免「经理办公室」被识别成开放办公） */
export const classifyRoomKind = (name?: string | null): RoomKind => {
  const n = String(name || '')
  if (/服务器|机房|弱电|idc|server/i.test(n)) return 'server'
  if (/经理|总监|老板|主管|独立办公室|manager|executive/i.test(n)) return 'manager'
  if (/会议|董事|洽谈|boardroom|meeting/i.test(n)) return 'meeting'
  if (/前台|接待|大堂|展厅|lobby|reception/i.test(n)) return 'reception'
  if (/茶水|咖啡|水吧|pantry|break/i.test(n)) return 'pantry'
  if (/电话间|专注|静音|booth|focus/i.test(n)) return 'booth'
  if (/休闲|休息|活动|lounge|relax/i.test(n)) return 'lounge'
  if (/储物|仓库|档案|storage|archive/i.test(n)) return 'storage'
  if (/开放办公|办公区|工位|办公|office|workstation/i.test(n)) return 'open_office'
  if (/客厅|起居|living/i.test(n)) return 'living'
  if (/主卧|次卧|卧室|儿童房|老人房|bedroom/i.test(n)) return 'bedroom'
  if (/厨房|kitchen/i.test(n)) return 'kitchen'
  if (/卫生间|浴室|洗手间|厕所|bath|toilet|wc/i.test(n)) return 'bath'
  if (/餐厅|dining/i.test(n)) return 'dining'
  if (/书房|study|工作间/i.test(n)) return 'study'
  if (/阳台|露台|balcony|terrace/i.test(n)) return 'balcony'
  if (/走廊|走道|过道|通道|corridor|hall/i.test(n)) return 'corridor'
  return 'generic'
}

const OFFICE_KINDS: RoomKind[] = [
  'open_office',
  'meeting',
  'manager',
  'reception',
  'pantry',
  'server',
  'lounge',
  'booth',
  'storage'
]

/** 识别方案整体风格：房间功能得分 + 方案名 / 点位关键词 */
export const detectPlanStyle = (input: { planName?: string; rooms?: any[]; items?: any[] }): PlanStyle => {
  let score = 0
  const rooms = input.rooms || []
  for (const room of rooms) {
    const kind = classifyRoomKind(room?.name || room?.roomName)
    if (OFFICE_KINDS.includes(kind)) score += 2
    else if (kind === 'corridor') score += 0.5
    else if (kind === 'bath' || kind === 'kitchen') score += 0
  }
  if (rooms.length === 0) {
    const text = `${input.planName || ''} ${(input.items || [])
      .map((it) => `${it?.productName || ''} ${it?.remark || ''}`)
      .join(' ')}`
    if (/办公|会议|前台|机房|工位|office|meeting/i.test(text)) score += 2
  }
  if (/办公|会议|企业|园区|总部|office|hq/i.test(input.planName || '')) score += 0.5
  const items = input.items || []
  for (const it of items) {
    if (/中央空调|多联机|新风机组|无线\s*ap|机柜|机房|精密空调/i.test(`${it?.productName || ''}`)) {
      score += 0.4
    }
  }
  return score >= 1.8 ? 'office' : 'home'
}

/** 地面材质分类：地毯 / 瓷砖 / 木地板 */
export const floorKindOf = (
  kind: RoomKind,
  name: string | undefined,
  style: PlanStyle
): 'carpet' | 'tile' | 'wood' => {
  if (style === 'office') {
    if (
      kind === 'corridor' ||
      kind === 'reception' ||
      kind === 'pantry' ||
      kind === 'bath' ||
      kind === 'kitchen' ||
      kind === 'server' ||
      kind === 'storage'
    ) {
      return 'tile'
    }
    return 'carpet'
  }
  if (
    kind === 'kitchen' ||
    kind === 'bath' ||
    kind === 'balcony' ||
    /厨房|卫生间|浴室|洗手间|阳台|露台/.test(name || '')
  ) {
    return 'tile'
  }
  return 'wood'
}

/** 计算每个房间的像素/世界包围盒（矩形外接框，用于自动布置） */
export const computeRoomBoxes = (rooms: any[], frame: any, ppm: number): RoomBox[] => {
  const out: RoomBox[] = []
  const pxPerM = ppm > 0 ? ppm : 100
  for (const room of rooms || []) {
    const poly = roomPolygonPx(room).map((p) => [p.x, p.y] as [number, number])
    if (poly.length < 3) continue
    let minX = Infinity
    let maxX = -Infinity
    let minY = Infinity
    let maxY = -Infinity
    for (const [x, y] of poly) {
      minX = Math.min(minX, x)
      maxX = Math.max(maxX, x)
      minY = Math.min(minY, y)
      maxY = Math.max(maxY, y)
    }
    const cxPx = (minX + maxX) / 2
    const cyPx = (minY + maxY) / 2
    const w = (maxX - minX) / pxPerM
    const d = (maxY - minY) / pxPerM
    if (w < 0.8 || d < 0.8) continue
    const cx = typeof frame?.toX === 'function' ? frame.toX(cxPx) : cxPx / pxPerM
    const cz = typeof frame?.toZ === 'function' ? frame.toZ(cyPx) : cyPx / pxPerM
    out.push({
      id: String(room?.id ?? room?.roomId ?? out.length),
      name: String(room?.name || room?.roomName || ''),
      kind: classifyRoomKind(room?.name || room?.roomName),
      minPxX: minX,
      maxPxX: maxX,
      minPxY: minY,
      maxPxY: maxY,
      cxPx,
      cyPx,
      cx,
      cz,
      w,
      d,
      area: w * d
    })
  }
  return out
}

const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v))

/** 家居风：按房间自动生成家具（毫米坐标，供 collectFurnitureGeometries 使用） */
export const generateHomeFurniture = (boxes: RoomBox[], ppm: number): AutoFurniture[] => {
  const list: AutoFurniture[] = []
  const pxPerM = ppm > 0 ? ppm : 100
  for (const b of boxes) {
    if (b.kind === 'corridor' || b.kind === 'server' || b.kind === 'booth') continue
    if (b.area < 2.2) continue
    const cx = (b.cxPx / pxPerM) * 1000
    const cy = (b.cyPx / pxPerM) * 1000
    const hw = b.w / 2 - 0.3
    const hd = b.d / 2 - 0.3
    if (hw < 0.35 || hd < 0.35) continue
    const base = { x: 0, y: 0, rot: 0 }
    const push = (
      type: string,
      name: string,
      dx: number,
      dz: number,
      w: number,
      d: number,
      h: number,
      rot = 0,
      color?: string
    ) => {
      // 控制尺寸不越界（旋转 90° 时交换宽深约束）
      const quarter = Math.abs(Math.round(rot / 90)) % 2 === 1
      const limW = quarter ? hd : hw
      const limD = quarter ? hw : hd
      const ww = clamp(w, 0.2, Math.max(0.25, limW * 2))
      const dd = clamp(d, 0.15, Math.max(0.2, limD * 2))
      const px = clamp(dx, -(hw - (quarter ? dd : ww) / 2), hw - (quarter ? dd : ww) / 2)
      const pz = clamp(dz, -(hd - (quarter ? ww : dd) / 2), hd - (quarter ? ww : dd) / 2)
      list.push({
        ...base,
        type,
        name,
        x: cx + px * 1000,
        y: cy + pz * 1000,
        w: Math.round(ww * 1000),
        d: Math.round(dd * 1000),
        h: Math.round(h * 1000),
        rot,
        color
      })
    }
    switch (b.kind) {
      case 'living': {
        const sofaW = clamp(b.w * 0.55, 1.5, 2.5)
        push('rug', '客厅地毯', 0, 0.1, Math.min(b.w * 0.62, 3.2), Math.min(b.d * 0.55, 2.4), 0.012, 0, '#cfd8e3')
        push('sofa', '三人沙发', 0, -hd + 0.65, sofaW, 0.92, 0.82, 0, '#8fa3b8')
        push('table', '茶几', 0, -hd + 0.65 + 0.95, Math.min(sofaW * 0.55, 1.2), 0.6, 0.42, 0, '#b08d6a')
        if (b.d >= 3.4) push('tv', '电视柜', 0, hd - 0.28, Math.min(sofaW * 0.9, 1.8), 0.38, 0.5, 0)
        push('plant', '绿植', Math.min(hw - 0.25, 1.2), -hd + 0.3, 0.5, 0.5, 1.2)
        if (hw >= 1.7) push('cabinet', '边柜', hw - 0.25, 0.2, 0.42, Math.min(1.4, hd), 0.8, 90)
        push('chair', '单人椅', Math.max(-hw + 0.5, -sofaW / 2 - 0.45), -hd + 1.35, 0.72, 0.72, 0.78, 30, '#c7a98b')
        push('lamp', '落地灯', Math.min(hw - 0.22, sofaW / 2 + 0.35), -hd + 0.5, 0.32, 0.32, 1.55)
        break
      }
      case 'bedroom': {
        const bedW = b.w >= 3.0 ? 1.8 : 1.5
        const bedD = clamp(b.d * 0.5, 1.9, 2.15)
        push('rug', '卧室地毯', 0, 0.2, Math.min(bedW + 0.7, b.w - 0.6), Math.min(bedD + 0.4, b.d - 0.6), 0.012, 0, '#d8d2c6')
        push('bed', '双人床', 0, -hd + 0.1 + bedD / 2, bedW, bedD, 0.55, 0)
        if (hw >= bedW / 2 + 0.42) {
          push('cabinet', '床头柜', -(bedW / 2 + 0.28), -hd + 0.32, 0.45, 0.4, 0.48)
          push('cabinet', '床头柜', bedW / 2 + 0.28, -hd + 0.32, 0.45, 0.4, 0.48)
        }
        if (b.w >= 2.8 && b.d >= 3.0) push('cabinet', '衣柜', hw - 0.3, 0.3, 0.55, Math.min(1.9, b.d * 0.4), 1.85, 90, '#d7dde5')
        push('plant', '绿植', hw - 0.28, hd - 0.28, 0.45, 0.45, 1.1)
        if (b.area >= 13) push('chair', '休闲椅', -hw + 0.55, hd - 0.65, 0.68, 0.68, 0.78, -25, '#bfa98f')
        if (b.w >= 2.8) push('lamp', '床头灯', -hw + 0.32, hd - 0.55, 0.3, 0.3, 1.4)
        break
      }
      case 'kitchen': {
        const count = b.w >= 3.6 ? 2 : 1
        const segW = Math.min((b.w - 0.9) / count - 0.1, 2.4)
        for (let i = 0; i < count; i++) {
          const dx = count === 1 ? 0 : (i === 0 ? -segW / 2 - 0.05 : segW / 2 + 0.05)
          push('cabinet', '橱柜', dx, -hd + 0.3, segW, 0.6, 0.86, 0, '#e2e5e9')
        }
        push('sink', '水槽', -segW / 2 + (count === 2 ? -0.55 : 0), -hd + 0.3, 0.72, 0.5, 0.2, 0)
        push('appliance', '灶台', segW / 2 + (count === 2 ? 0.55 : 0), -hd + 0.3, 0.62, 0.5, 0.14, 0)
        if (hw >= 1.3) push('appliance', '冰箱', hw - 0.35, -hd + 0.4, 0.7, 0.68, 1.85, 0, '#c9cfd6')
        if (b.area >= 7.5) {
          push('table', '餐桌', 0, 0.35, Math.min(1.2, b.w * 0.45), 0.75, 0.75, 0, '#c2a27e')
          push('chair', '餐椅', -0.42, 0.35 + 0.62, 0.44, 0.44, 0.86, 180, '#9aa3ad')
          push('chair', '餐椅', 0.42, 0.35 + 0.62, 0.44, 0.44, 0.86, 180, '#9aa3ad')
        }
        break
      }
      case 'bath': {
        push('toilet', '马桶', -hw + 0.42, -hd + 0.45, 0.42, 0.68, 0.72, 0)
        push('sink', '洗手台', hw - 0.42, -hd + 0.4, 0.8, 0.48, 0.82, 90)
        if (b.w >= 2.4 && b.d >= 2.2) push('shower', '淋浴房', hw - 0.52, hd - 0.55, 0.95, 0.95, 2.0, 0)
        else if (b.area >= 4.2) push('bathtub', '浴缸', 0.1, hd - 0.42, Math.min(b.w - 0.6, 1.7), 0.75, 0.55, 0)
        if (b.area >= 5.2) push('washer', '洗衣机', -hw + 0.42, hd - 0.4, 0.6, 0.6, 0.85, 0)
        break
      }
      case 'dining': {
        push('rug', '餐厅地毯', 0, 0, Math.min(b.w * 0.6, 2.6), Math.min(b.d * 0.6, 2.0), 0.012, 0, '#d9cdbb')
        push('table', '餐桌', 0, 0, Math.min(1.6, b.w * 0.5), 0.9, 0.75, 0, '#b38f69')
        const chairs: Array<[number, number, number]> = [
          [-0.45, 0.72, 180],
          [0.45, 0.72, 180],
          [-0.45, -0.72, 0],
          [0.45, -0.72, 0]
        ]
        for (const [dx, dz, r] of chairs) push('chair', '餐椅', dx, dz, 0.44, 0.44, 0.86, r, '#98a2ad')
        if (hw >= 1.6) push('cabinet', '餐边柜', hw - 0.25, 0, 0.42, Math.min(1.5, b.d - 1.0), 0.85, 90)
        break
      }
      case 'study': {
        push('table', '书桌', 0, -hd + 0.5, Math.min(1.5, b.w * 0.55), 0.65, 0.75, 0, '#b28f6d')
        push('chair', '办公椅', 0, -hd + 1.25, 0.55, 0.55, 0.92, 180, '#8e99a6')
        if (hw >= 1.3) push('cabinet', '书柜', hw - 0.28, -0.1, 0.42, Math.min(1.8, b.d - 0.9), 1.95, 90)
        push('plant', '绿植', -hw + 0.32, hd - 0.35, 0.45, 0.45, 1.15)
        push('rug', '书房地毯', 0, 0.3, Math.min(b.w - 1.0, 2.0), Math.min(b.d - 1.1, 1.6), 0.012, 0, '#c6ccd3')
        push('lamp', '落地灯', -hw + 0.35, -hd + 0.5, 0.3, 0.3, 1.5)
        break
      }
      case 'balcony': {
        push('plant', '绿植', -hw + 0.35, -hd + 0.35, 0.5, 0.5, 1.1)
        if (b.w >= 2.2) push('plant', '绿植', hw - 0.35, hd - 0.35, 0.55, 0.55, 1.25)
        if (b.area >= 4.2) {
          push('table', '休闲桌', 0, 0, 0.6, 0.6, 0.55, 0, '#b8a184')
          push('chair', '休闲椅', 0.55, 0, 0.55, 0.55, 0.78, 0, '#9da7b3')
        }
        break
      }
      default: {
        if (b.area >= 6) {
          push('rug', '地毯', 0, 0, Math.min(b.w * 0.55, 2.2), Math.min(b.d * 0.55, 1.8), 0.012, 0, '#d5d0c8')
          push('table', '桌子', 0, 0, Math.min(1.2, b.w * 0.45), 0.7, 0.74, 0, '#b69472')
          push('cabinet', '储物柜', hw - 0.3, 0, 0.42, Math.min(1.2, b.d - 0.8), 0.9, 90)
          push('plant', '绿植', -hw + 0.3, -hd + 0.3, 0.45, 0.45, 1.05)
        } else {
          push('cabinet', '储物柜', 0, -hd + 0.3, Math.min(b.w - 0.5, 1.0), 0.42, 0.9, 0)
        }
      }
    }
  }
  return list
}

interface LocalPlacer {
  p: (model: string, u: number, v: number, rot?: number, y?: number, scale?: number) => void
}

const placeLocal = (placements: OfficePlacement[], cx: number, cz: number, baseRot: number): LocalPlacer => ({
  p: (model, u, v, rot = 0, y = 0, scale = 1) => {
    const cos = Math.cos(baseRot)
    const sin = Math.sin(baseRot)
    placements.push({
      model,
      x: cx + u * cos + v * sin,
      z: cz - u * sin + v * cos,
      rot: baseRot + rot,
      y,
      scale
    })
  }
})

/** 办公风：输出 CC0 办公家具套件摆放（世界坐标，米） */
export const generateOfficePlacements = (boxes: RoomBox[]): OfficePlacement[] => {
  const placements: OfficePlacement[] = []
  for (const b of boxes) {
    if (b.area < 2.4) continue
    const hw = b.w / 2
    const hd = b.d / 2
    const long = b.w >= b.d
    const baseRot = long ? 0 : Math.PI / 2
    // local u 沿长边（baseRot 后），v 沿短边；长边长度 lw、短边 ld
    const lw = long ? b.w : b.d
    const ld = long ? b.d : b.w
    const hlw = lw / 2
    const hld = ld / 2
    const { p } = placeLocal(placements, b.cx, b.cz, baseRot)

    switch (b.kind) {
      case 'open_office': {
        const usableW = Math.max(0.5, lw - 1.4)
        const usableD = Math.max(0.5, ld - 1.4)
        const colGap = 1.78
        const rowGap = 2.15
        const cols = Math.max(1, Math.floor((usableW + (colGap - 1.6)) / colGap))
        const rows = Math.max(1, Math.floor((usableD + (rowGap - 0.8)) / rowGap))
        const cap = clamp(Math.floor(b.area / 9.5), 2, 8)
        let placed = 0
        const totalRowsWanted = Math.min(rows, Math.ceil(cap / cols))
        for (let r = 0; r < totalRowsWanted && placed < cap; r++) {
          const rowCount = Math.min(cols, cap - placed)
          const v = (r - (totalRowsWanted - 1) / 2) * rowGap
          for (let i = 0; i < rowCount; i++) {
            const u = (i - (rowCount - 1) / 2) * colGap
            p('desk_1600', u, v, 0)
            p('chair_task_armless', u, v + 0.74, Math.PI)
            p('monitor24', u, v - 0.14, 0, 0.74, 1)
            p('desk_light', u + 0.52, v - 0.2, 0, 0.74, 1)
            placed++
          }
        }
        // 长边尽头的绿植点缀
        if (lw >= 7) {
          p('planter', -hlw + 0.45, hld - 0.5, 0)
          p('planter', hlw - 0.45, -hld + 0.5, 0)
        }
        break
      }
      case 'meeting': {
        const lp = Math.min(2.4, lw - 2.0)
        const bp = Math.min(1.2, ld - 2.0)
        if (lp >= 2.0 && bp >= 1.0) {
          p('table_board8', 0, 0, 0)
          const longCount = 3
          for (let i = 0; i < longCount; i++) {
            const u = (i - (longCount - 1) / 2) * 0.82
            p('chair_meeting', u, -0.92, 0)
            p('chair_meeting', u, 0.92, Math.PI)
          }
          p('chair_meeting', -lp / 2 - 0.42, 0, Math.PI / 2)
          p('chair_meeting', lp / 2 + 0.42, 0, -Math.PI / 2)
        } else {
          p('table_round4', 0, 0, 0, 0, Math.max(0.78, Math.min(1, b.area / 24)))
          p('chair_meeting', 0, -0.85, 0)
          p('chair_meeting', 0, 0.85, Math.PI)
          p('chair_meeting', -0.85, 0, Math.PI / 2)
          p('chair_meeting', 0.85, 0, -Math.PI / 2)
        }
        // 远墙屏幕与绿植
        if (b.w >= 3.8) {
          p('screen_wall', 0, -hld + 0.16, 0, 1.05, 1)
        }
        p('planter', -hlw + 0.45, hld - 0.5, 0)
        p('planter', hlw - 0.45, hld - 0.5, 0)
        break
      }
      case 'manager': {
        const deskV = -hld + 1.05
        p('desk_exec', 0, deskV, 0)
        p('chair_exec', 0, deskV - 0.78, 0)
        p('monitor24', 0, deskV - 0.18, 0, 0.74, 1)
        p('laptop', 0.48, deskV - 0.1, 0.15, 0.74, 1)
        if (hlw >= 2.2) p('credenza', hlw - 0.3, deskV + 0.5, -Math.PI / 2)
        if (hld >= 2.2) p('bookcase', -hlw + 0.36, -0.2, Math.PI / 2)
        if (lw >= 4.6 && ld >= 3.4) {
          p('armchair', -hlw + 0.85, hld - 0.85, Math.PI / 4)
          p('table_round4', -hlw + 0.85, hld - 1.9, 0, 0, 0.62)
        }
        p('planter', hlw - 0.45, hld - 0.5, 0)
        p('wall_art', 0, -hld + 0.09, 0, 1.25, 1)
        break
      }
      case 'reception': {
        // 前台接待台靠入口一侧，面向大厅
        const deskV = Math.min(hld - 1.4, 0.4)
        p('desk_1800', 0, deskV, 0)
        p('chair_task', 0, deskV - 0.78, 0)
        p('monitor24', -0.4, deskV - 0.15, 0, 0.74, 1)
        p('sofa2', -hlw + 1.0, hld - 1.1, 0)
        p('armchair', -hlw + 2.45, hld - 1.05, -Math.PI / 4)
        p('table_round4', -hlw + 1.75, hld - 2.1, 0, 0, 0.55)
        p('planter', hlw - 0.5, hld - 0.6, 0)
        p('planter', -hlw + 0.5, -hld + 0.55, 0)
        if (lw >= 7) p('wall_art', 0, -hld + 0.09, 0, 1.35, 1.15)
        break
      }
      case 'pantry': {
        if (lw >= 3.0) {
          p('credenza', -Math.min(1.1, lw / 4), -hld + 0.32, 0)
          if (lw >= 4.6) p('credenza', Math.min(1.1, lw / 4), -hld + 0.32, 0)
        } else {
          p('credenza', 0, -hld + 0.32, 0)
        }
        const tp = clamp(Math.min(lw, ld) * 0.38, 0.55, 0.95)
        p('table_round4', 0, 0.4, 0, 0, tp)
        p('chair_meeting', 0, 0.4 - 0.85 * tp, 0)
        p('chair_meeting', 0, 0.4 + 0.85 * tp, Math.PI)
        if (lw >= 3.4) {
          p('chair_meeting', -0.85 * tp, 0.4, Math.PI / 2)
        }
        if (lw >= 3.2 || ld >= 3.2) p('printer', hlw - 0.55, -hld + 0.35, 0)
        p('planter', -hlw + 0.45, hld - 0.5, 0)
        break
      }
      case 'lounge': {
        p('sofa2', -Math.min(hlw - 1.3, 1.1), -hld + 0.75, 0)
        p('armchair', Math.min(hlw - 0.9, 1.3), -hld + 1.15, Math.PI / 5)
        p('table_round4', 0, -hld + 2.0, 0, 0, 0.62)
        if (hlw >= 2.6) p('bookcase', -hlw + 0.36, 0.2, Math.PI / 2)
        p('planter', hlw - 0.45, hld - 0.5, 0)
        p('planter', -hlw + 0.5, hld - 0.5, 0)
        break
      }
      case 'booth': {
        if (b.w >= 3.4) {
          const u0 = -b.w / 4 + 0.2
          const u1 = b.w / 4 - 0.2
          p('booth', u0, 0, 0)
          p('booth', u1, 0, 0)
        } else {
          p('booth', 0, 0, 0)
        }
        p('planter', hlw - 0.4, hld - 0.45, 0)
        break
      }
      case 'storage': {
        const rows = hld >= 2 ? 2 : 1
        for (let r = 0; r < rows; r++) {
          const v = rows === 1 ? 0 : r === 0 ? -1.0 : 1.0
          const count = Math.max(1, Math.min(4, Math.floor((lw - 1.0) / 1.1)))
          for (let i = 0; i < count; i++) {
            const u = (i - (count - 1) / 2) * 1.05
            p('credenza', u, v, 0)
          }
        }
        break
      }
      case 'corridor': {
        const n = Math.max(1, Math.floor(lw / 4.5))
        for (let i = 0; i < n; i++) {
          const u = (i - (n - 1) / 2) * 4.2
          const v = i % 2 === 0 ? -hld + 0.42 : hld - 0.42
          p('planter', u, v, 0)
        }
        if (lw >= 9 && ld >= 2.4) p('divider_slat', 0, hld - 0.35, 0)
        break
      }
      case 'living':
      case 'bedroom':
      case 'study':
      case 'dining':
      case 'balcony':
      case 'generic':
      case 'kitchen': {
        // 办公风强制套用到非办公命名房间时的合理降级布置
        if (b.kind === 'kitchen' || b.kind === 'balcony') {
          if (b.kind === 'balcony') {
            p('armchair', 0, 0, Math.PI / 6)
            p('planter', -hlw + 0.45, -hld + 0.45, 0)
            if (lw >= 2.6) p('planter', hlw - 0.45, hld - 0.45, 0)
          }
          break
        }
        if (b.kind === 'study' || (b.kind === 'bedroom' && b.area >= 9)) {
          p('desk_1600', 0, -hld + 1.0, 0)
          p('chair_task', 0, -hld + 1.75, Math.PI)
          p('monitor24', 0, -hld + 0.85, 0, 0.74, 1)
          if (hlw >= 1.8) p('bookcase', hlw - 0.34, -0.1, -Math.PI / 2)
          p('planter', -hlw + 0.4, hld - 0.45, 0)
          break
        }
        if (b.kind === 'dining' && b.area >= 10) {
          p('table_board8', 0, 0, 0, 0, clamp(lw / 5, 0.8, 1))
          for (const u of [-0.8, 0, 0.8]) {
            p('chair_meeting', u, -0.9, 0)
            p('chair_meeting', u, 0.9, Math.PI)
          }
          break
        }
        if (b.kind === 'living' || b.area >= 10) {
          p('sofa2', -Math.min(hlw - 1.2, 0.9), -hld + 0.8, 0)
          p('armchair', Math.min(hlw - 0.9, 1.2), -hld + 1.15, Math.PI / 5)
          p('table_round4', 0, -hld + 2.0, 0, 0, 0.58)
          if (hlw >= 2.4) p('bookcase', -hlw + 0.36, 0.3, Math.PI / 2)
          p('planter', hlw - 0.45, hld - 0.5, 0)
        } else if (b.area >= 6) {
          p('table_round4', 0, 0, 0, 0, 0.72)
          p('chair_meeting', 0, -0.75, 0)
          p('chair_meeting', 0, 0.75, Math.PI)
          p('planter', hlw - 0.4, -hld + 0.42, 0)
        } else {
          p('planter', 0, 0, 0)
        }
        break
      }
      default:
        break
    }
  }
  return placements
}


/** 办公风里的湿区/茶水区程序化补充件（洁具等非套件内容） */
export const generateOfficeExtras = (boxes: RoomBox[], ppm: number): AutoFurniture[] => {
  const wet: RoomBox[] = boxes.filter(
    (b) => b.kind === 'bath' || b.kind === 'kitchen' || (b.kind === 'pantry' && b.area < 8)
  )
  const pseudo = wet.map((b) => ({ ...b, kind: (b.kind === 'bath' ? 'bath' : 'kitchen') as RoomKind }))
  return generateHomeFurniture(pseudo, ppm)
}