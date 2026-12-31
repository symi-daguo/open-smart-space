/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * TwinManifest 0.2.0 生成
 *
 * 把方案设计器数据（房间/墙体/点位/家具）转成一份合规的 TwinManifest：
 * 已有方案无需 Blender / GLB 素材也能直接进入 3D 数字孪生，由程序化几何兜底；
 * 导出 GLB + twin.json 后，同一份契约也可被外部建模工具往返编辑。
 */
import type { DesignerFloorplan, DesignerItem, DesignerRoom, DesignerWall } from '@/api/saas/plan/designer'
import { adapterFromDomain } from './subsystem'
import type { TwinAdapter, TwinBinding, TwinCamera, TwinManifest, TwinNode, TwinRoom } from './types'

export const ROOM_PALETTE = [
  '#6fa8ff',
  '#ffd36e',
  '#63d6a4',
  '#b28cff',
  '#b9c5d6',
  '#ff9f7a',
  '#7dd3fc',
  '#f9a8d4'
]

export const ALL_SUBSYSTEMS = [
  'floor',
  'camera',
  'control_panel',
  'lighting',
  'hvac',
  'curtain',
  'door_window',
  'access',
  'smoke',
  'water_leak',
  'water_valve',
  'network'
]

export const adapterEnum: TwinAdapter[] = [
  'light',
  'switch',
  'cover',
  'climate',
  'sensor',
  'binary_sensor',
  'lock',
  'fan',
  'camera',
  'valve',
  'media_player',
  'scene',
  'script',
  'button'
]

const SLUG_RE = /^[a-z0-9][a-z0-9_-]{0,63}$/

export interface PlanFrame {
  ppm: number
  imgW: number
  imgH: number
  cxPx: number
  cyPx: number
  toX: (px: number) => number
  toZ: (py: number) => number
}

/** 统一坐标换算：平面图像素 → 3D 米（以图片中心为原点，1 unit = 1 米） */
export const createPlanFrame = (floorplan: DesignerFloorplan | null | undefined): PlanFrame => {
  const rawScale = Number((floorplan as any)?.scaleRatio)
  const ppm = Number.isFinite(rawScale) && rawScale > 0 ? rawScale : 119
  const imgW = Number((floorplan as any)?.imageWidth) > 0 ? Number((floorplan as any).imageWidth) : 1200
  const imgH = Number((floorplan as any)?.imageHeight) > 0 ? Number((floorplan as any).imageHeight) : 800
  const cxPx = imgW / 2
  const cyPx = imgH / 2
  return {
    ppm,
    imgW,
    imgH,
    cxPx,
    cyPx,
    toX: (px: number) => (px - cxPx) / ppm,
    toZ: (py: number) => (py - cyPx) / ppm
  }
}

export interface PlanPoint {
  x: number
  y: number
}

/** 房间轮廓（像素坐标）；矩形与多边形统一成点数组 */
export const roomPolygonPx = (room: DesignerRoom | any): PlanPoint[] => {
  if (!room) return []
  const poly = Array.isArray(room.polygon) ? room.polygon : null
  if (Number(room.shapeType) === 2 && poly && poly.length >= 3) {
    return poly
      .map((p: any) => ({ x: Number(p?.x), y: Number(p?.y) }))
      .filter((p: PlanPoint) => Number.isFinite(p.x) && Number.isFinite(p.y))
  }
  const x = Number(room.rectX)
  const y = Number(room.rectY)
  const w = Number(room.rectW)
  const h = Number(room.rectH)
  if (Number.isFinite(x) && Number.isFinite(y) && w > 0 && h > 0) {
    return [
      { x, y },
      { x: x + w, y },
      { x: x + w, y: y + h },
      { x, y: y + h }
    ]
  }
  if (poly && poly.length >= 3) {
    return poly
      .map((p: any) => ({ x: Number(p?.x), y: Number(p?.y) }))
      .filter((p: PlanPoint) => Number.isFinite(p.x) && Number.isFinite(p.y))
  }
  return []
}

export const polygonArea = (pts: PlanPoint[]): number => {
  if (pts.length < 3) return 0
  let sum = 0
  for (let i = 0; i < pts.length; i++) {
    const a = pts[i]
    const b = pts[(i + 1) % pts.length]
    sum += a.x * b.y - b.x * a.y
  }
  return Math.abs(sum) / 2
}

export const polygonCentroid = (pts: PlanPoint[]): PlanPoint => {
  if (!pts.length) return { x: 0, y: 0 }
  let sx = 0
  let sy = 0
  for (const p of pts) {
    sx += p.x
    sy += p.y
  }
  return { x: sx / pts.length, y: sy / pts.length }
}

export const pointInPolygon = (pt: PlanPoint, pts: PlanPoint[]): boolean => {
  if (pts.length < 3) return false
  let inside = false
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const xi = pts[i].x
    const yi = pts[i].y
    const xj = pts[j].x
    const yj = pts[j].y
    const intersect =
      yi > pt.y !== yj > pt.y && pt.x < ((xj - xi) * (pt.y - yi)) / (yj - yi + 1e-9) + xi
    if (intersect) inside = !inside
  }
  return inside
}

export const slugify = (raw: any, prefix = ''): string => {
  const body = String(raw ?? '')
    .toLowerCase()
    .replace(/[^a-z0-9_-]+/g, '_')
    .replace(/^_+/, '')
    .slice(0, 48)
  const safe = body || 'x'
  const withPrefix = `${prefix}${safe}`
  return SLUG_RE.test(withPrefix) ? withPrefix : `n_${withPrefix}`.slice(0, 64)
}

export const roomIdOf = (room: DesignerRoom | any): string => `room_${slugify(room?.id, 'r')}`
export const itemNodeIdOf = (item: DesignerItem | any): string => `item_${slugify(item?.id, 'i')}`
export const itemMeshNameOf = (item: DesignerItem | any): string => `Device_${slugify(item?.id, 'i')}`
export const roomMeshNameOf = (room: DesignerRoom | any): string => `Room_${slugify(room?.id, 'r')}`

const domainFromPointType = (pt: any): string => {
  switch (Number(pt)) {
    case 1:
      return 'light'
    case 4:
      return 'sensor'
    case 5:
      return 'cover'
    case 6:
      return 'climate'
    default:
      return 'switch'
  }
}

const itemAdapter = (item: DesignerItem): TwinAdapter => {
  const text = `${item?.productName || ''} ${item?.remark || ''}`.toLowerCase()
  if (/烟雾|烟感|水浸|漏水|门磁|门窗|燃气|报警/.test(text)) return 'binary_sensor'
  if (/摄像|监控|camera/.test(text)) return 'camera'
  if (/门锁|门禁|可视对讲|\block\b|access/.test(text)) return 'lock'
  if (/水阀|总阀|阀门|\bvalve\b/.test(text)) return 'valve'
  const domain = String((item as any)?.deviceVisual?.domain || (item as any)?.deviceDomain || '').toLowerCase()
  if (domain) return adapterFromDomain(domain)
  return adapterFromDomain(domainFromPointType(item?.pointType))
}

const pointTypeName = (pt: any): string => {
  switch (Number(pt)) {
    case 1:
      return '灯具'
    case 2:
      return '开关'
    case 3:
      return '插座'
    case 4:
      return '传感器'
    case 5:
      return '窗帘'
    case 6:
      return '空调'
    case 7:
      return '控制面板'
    default:
      return '设备'
  }
}

export interface BuildManifestInput {
  planId?: any
  planName?: string
  floorplan: DesignerFloorplan | null | undefined
  rooms: DesignerRoom[]
  items: DesignerItem[]
  walls: DesignerWall[]
  glbName?: string
}

export interface BuiltManifest {
  manifest: TwinManifest
  frame: PlanFrame
  itemRoom: Map<string, string>
  roomPolys: Map<string, PlanPoint[]>
  bounds: { minX: number; maxX: number; minZ: number; maxZ: number; width: number; depth: number }
}

const round3 = (n: number) => Math.round(n * 1000) / 1000

export const buildTwinManifest = (input: BuildManifestInput): BuiltManifest => {
  const { floorplan, rooms, items, walls } = input
  const frame = createPlanFrame(floorplan)
  const rootId = slugify(input.planId != null ? `plan_${input.planId}` : 'plan_local')
  const floorLabel = floorplan?.name || '一层'

  const mRooms: TwinRoom[] = []
  const roomPolys = new Map<string, PlanPoint[]>()
  const roomCenters = new Map<string, PlanPoint>()
  const roomNodes: TwinNode[] = []
  const roomCameras: TwinCamera[] = []

  ;(rooms || []).forEach((room, index) => {
    const pts = roomPolygonPx(room)
    if (pts.length < 3) return
    const id = roomIdOf(room)
    const areaPx = polygonArea(pts)
    const areaSqm =
      Number((room as any).areaSqm) > 0
        ? Number((room as any).areaSqm)
        : Math.round((areaPx / (frame.ppm * frame.ppm)) * 10) / 10
    const color = ROOM_PALETTE[index % ROOM_PALETTE.length]
    const name = String(room.name || `房间 ${index + 1}`).slice(0, 60)
    mRooms.push({
      id,
      name,
      floor_id: 'f1',
      area_m2: areaSqm > 0 ? areaSqm : 1,
      camera_id: `${id}_view`,
      color
    })
    roomPolys.set(id, pts)
    const center = polygonCentroid(pts)
    roomCenters.set(id, center)
    roomNodes.push({
      id,
      name,
      mesh_node: roomMeshNameOf(room),
      room_id: id,
      kind: 'room',
      tags: ['room']
    })

    const cX = frame.toX(center.x)
    const cZ = frame.toZ(center.y)
    let minX = Infinity
    let maxX = -Infinity
    let minZ = Infinity
    let maxZ = -Infinity
    for (const p of pts) {
      const x = frame.toX(p.x)
      const z = frame.toZ(p.y)
      if (x < minX) minX = x
      if (x > maxX) maxX = x
      if (z < minZ) minZ = z
      if (z > maxZ) maxZ = z
    }
    const span = Math.max(maxX - minX, maxZ - minZ, 2.2)
    roomCameras.push({
      id: `${id}_view`,
      name: `${name}视角`,
      position: [round3(cX), round3(0.3 + span * 1.15), round3(cZ + span * 0.92)],
      target: [round3(cX), 0.3, round3(cZ)],
      zoom: 1.45,
      room_id: id
    })
  })

  // 点位归属房间：几何命中优先，其次 roomId，最后最近房间中心（只影响面包屑）
  const roomForItem = (item: DesignerItem): string | null => {
    const px = Number(item.posX)
    const py = Number(item.posY)
    if (!Number.isFinite(px) || !Number.isFinite(py)) return null
    for (const [rid, pts] of roomPolys) {
      if (pointInPolygon({ x: px, y: py }, pts)) return rid
    }
    const declared = (rooms || []).find((r) => String(r.id) === String(item.roomId))
    if (declared) {
      const rid = roomIdOf(declared)
      if (roomPolys.has(rid)) return rid
    }
    let best: string | null = null
    let bestD = Infinity
    for (const [rid, c] of roomCenters) {
      const d = (c.x - px) ** 2 + (c.y - py) ** 2
      if (d < bestD) {
        bestD = d
        best = rid
      }
    }
    return best
  }

  const itemRoom = new Map<string, string>()
  const deviceNodes: TwinNode[] = []
  const bindings: TwinBinding[] = []

  for (const item of items || []) {
    const px = Number(item.posX)
    const py = Number(item.posY)
    if (!Number.isFinite(px) || !Number.isFinite(py)) continue
    const nodeId = itemNodeIdOf(item)
    const adapter = itemAdapter(item)
    const roomId = roomForItem(item)
    if (roomId) itemRoom.set(String(item.id), roomId)
    const name = String(item.productName || pointTypeName(item.pointType) || '设备').slice(0, 80)
    const node: TwinNode = {
      id: nodeId,
      name,
      mesh_node: itemMeshNameOf(item),
      kind: adapter === 'sensor' || adapter === 'binary_sensor' ? 'marker' : 'device',
      tags: [adapter],
      pick_radius: 0.3
    }
    if (roomId) node.room_id = roomId
    deviceNodes.push(node)

    const visual = (item as any).deviceVisual
    const options: Record<string, any> = {
      item_id: String(item.id),
      source: visual?.source || 'local',
      point_type: item.pointType ?? null
    }
    if (item.deviceId != null) options.device_id = String(item.deviceId)
    bindings.push({
      id: `bind_${nodeId}`,
      node_id: nodeId,
      entity_id: `${adapter}.${nodeId}`,
      adapter,
      options
    })
  }

  let minX = Infinity
  let maxX = -Infinity
  let minZ = Infinity
  let maxZ = -Infinity
  const include = (x: number, z: number) => {
    if (x < minX) minX = x
    if (x > maxX) maxX = x
    if (z < minZ) minZ = z
    if (z > maxZ) maxZ = z
  }
  for (const pts of roomPolys.values()) {
    for (const p of pts) include(frame.toX(p.x), frame.toZ(p.y))
  }
  for (const w of walls || []) {
    for (const [x, y] of [
      [w.x1, w.y1],
      [w.x2, w.y2]
    ]) {
      const nx = Number(x)
      const ny = Number(y)
      if (Number.isFinite(nx) && Number.isFinite(ny)) include(frame.toX(nx), frame.toZ(ny))
    }
  }
  for (const item of items || []) {
    const px = Number(item.posX)
    const py = Number(item.posY)
    if (Number.isFinite(px) && Number.isFinite(py)) include(frame.toX(px), frame.toZ(py))
  }
  if (!Number.isFinite(minX)) {
    minX = -4
    maxX = 4
    minZ = -3
    maxZ = 3
  }
  const pad = 0.6
  minX -= pad
  maxX += pad
  minZ -= pad
  maxZ += pad
  const width = Math.max(4, maxX - minX)
  const depth = Math.max(4, maxZ - minZ)
  const centerX = (minX + maxX) / 2
  const centerZ = (minZ + maxZ) / 2
  const span = Math.max(width, depth)
  const bounds = { minX, maxX, minZ, maxZ, width, depth }

  const overview: TwinCamera = {
    id: 'overview',
    name: '全屋总览',
    // 斜向 3/4 视角：比正俯视更有立体感（与交互拖拽后的默认观感一致）
    position: [round3(centerX + span * 0.55), round3(0.35 + span * 1.0), round3(centerZ + span * 0.85)],
    target: [round3(centerX), 0.35, round3(centerZ)],
    zoom: 1,
    room_id: null
  }

  const floorLevel = Math.max(1, Math.min(99, Number((floorplan as any)?.floorIndex ?? 0) + 1 || 1))
  const manifest: TwinManifest = {
    schema_version: '0.2.0',
    id: rootId,
    name: `${input.planName || '方案'} · ${floorLabel}`,
    description: '由 open-smart-space 方案数据自动生成的三维数字孪生场景（TwinManifest 0.2.0）',
    units: 'metric',
    scene: {
      glb: input.glbName || 'scene.glb',
      up_axis: 'Y',
      unit: 'm',
      scale: 1,
      background: '#e7edf4'
    },
    cameras: [overview, ...roomCameras],
    floors: [
      {
        id: 'f1',
        name: floorLabel,
        level: floorLevel,
        visible_by_default: true
      }
    ],
    ui: {
      default_floor_id: 'f1',
      default_camera_id: 'overview',
      theme: 'light',
      show_room_labels: true,
      room_tint: true,
      modules: ['devices', 'environment', 'energy', 'security'],
      subsystems: ALL_SUBSYSTEMS
    },
    rooms: mRooms,
    nodes: [...roomNodes, ...deviceNodes],
    bindings,
    actions: [],
    paths: [],
    theme: { accent: '#2f7cf6', warm: '#ffb454' }
  }

  return { manifest, frame, itemRoom, roomPolys, bounds }
}