/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 照度模拟（朗伯点光源模型）
 *
 * 计算口径（规格 B2）：
 * - 计算面 0.75 m，网格 0.25 m，维护系数 0.8；
 * - 朗伯点光源 + 余弦修正：E = Φ·MF·h² / (π·d⁴)；
 * - 墙体/门窗遮挡：墙段求交，矮墙射线高于墙顶不遮挡；门开/洞通过，门关/窗遮挡；
 * - 输出 avg/min/max/U0/LPD、达标判定、不达标阈值说明与免责声明。
 *
 * 纯函数：不读随机数、不读系统时间；elapsedMs 由 Worker 外层填入。
 */

import type {
  AnalysisRoom,
  AnalysisWall,
  IlluminanceInput,
  IlluminanceLegendItem,
  IlluminanceResult,
  IlluminanceRoomStat,
  IlluminanceSummary
} from './types'
import {
  DEFAULT_CEILING_HEIGHT_M,
  DEFAULT_MAINTENANCE_FACTOR,
  matchStandard
} from './standards'
import {
  finite,
  pointInRooms,
  roomAreaPx,
  roomsBbox,
  segmentIntersect,
  wallEndpoints,
  wallLengthPx
} from './geometry'
import { illuminanceLegend } from './colorScale'

const DEFAULT_GRID_STEP_M = 0.25
const DEFAULT_WORK_PLANE_M = 0.75

export const ILLUMINANCE_THRESHOLD_NOTE =
  '不达标高亮：网格照度低于所在房间标准值（GB 50034-2013 参考值）'

export const ILLUMINANCE_DISCLAIMER =
  '本结果为基于朗伯点光源模型与 0.75 m 计算面的快速设计估算，已计入维护系数与墙体/门窗遮挡，不含家具、反射面与灯具实际配光文件（IES）；不作为施工图审查或照度验收依据，工程实施请以现行 GB 50034-2013 及现场实测/专业软件为准。'

const SCALE_MISSING_NOTE = '请先标定比例尺'

const round1 = (v: number): number => Math.round(v * 10) / 10
const round2 = (v: number): number => Math.round(v * 100) / 100

/**
 * 单灯在水平面上某点的照度（不含遮挡判定）。
 * 供内核与单测直接核对公式：
 *   正下方 E = Φ·MF / (π·h²)；偏移 r 处 E = Φ·MF·h² / (π·(r²+h²)²)。
 * @param h 灯具到计算面的垂直距离（米），h<=0 时返回 0
 * @param dxM/dyM 水平偏移（米）
 * @param beamAngleDeg 光束全角（度）；0 或无效表示不截断
 */
export function pointLightLx(
  fluxLm: number,
  maintenanceFactor: number,
  h: number,
  dxM: number,
  dyM: number,
  beamAngleDeg: number
): number {
  if (!(h > 0)) return 0
  if (!(fluxLm > 0) || !(maintenanceFactor > 0)) return 0
  const d2 = dxM * dxM + dyM * dyM + h * h
  const d = Math.sqrt(d2)
  const cosTheta = h / d
  const theta = Math.acos(Math.min(1, Math.max(-1, cosTheta)))
  const halfDeg = beamAngleDeg / 2
  if (beamAngleDeg > 0 && beamAngleDeg < 180 && theta > (halfDeg * Math.PI) / 180) return 0
  return (fluxLm * maintenanceFactor * h * h) / (Math.PI * d2 * d2)
}

/** 开口判定结果：通过 / 遮挡 */
type OpeningVerdict = 'pass' | 'block'

function openingVerdict(wall: AnalysisWall, u: number): OpeningVerdict {
  const openings = wall.openings || []
  const length = wallLengthPx(wall)
  if (length <= 0) return 'block'
  for (const op of openings) {
    const center = finite(op.offsetRatio, 0.5)
    const halfRatio = length > 0 ? finite(op.widthPx) / 2 / length : 0
    if (Math.abs(u - center) > halfRatio) continue
    const type = op.openingType
    if (type === 1) {
      // 门：绑了门磁/状态以 open 为准，否则看手动状态（1 = 开）
      const open =
        op.deviceId != null && op.open != null ? op.open === true : op.manualState === 1
      return open ? 'pass' : 'block'
    }
    if (type === 2) return 'block' // 窗：室内灯不借窗穿墙
    return 'pass' // 洞
  }
  return 'block'
}

/**
 * 灯点 → 格点线段是否被墙体/门窗遮挡。
 * 暴露给单测核对：墙遮挡 / 开门通过 / 窗遮挡 / 矮墙跨过不遮挡。
 */
export function isLineBlocked(
  walls: AnalysisWall[],
  x1: number,
  y1: number,
  x2: number,
  y2: number,
  ceilingHeight: number,
  workPlaneM: number
): boolean {
  for (const wall of walls) {
    const { x1: wx1, y1: wy1, x2: wx2, y2: wy2 } = wallEndpoints(wall)
    const hit = segmentIntersect(x1, y1, x2, y2, wx1, wy1, wx2, wy2)
    if (!hit) continue
    const wallTop = finite(wall.heightM, 0) > 0 ? finite(wall.heightM) : ceilingHeight
    // 交点射线高度；高于墙顶 → 跨过矮墙上方，不遮挡
    const z = ceilingHeight + (workPlaneM - ceilingHeight) * hit.t
    if (z > wallTop) continue
    if (openingVerdict(wall, hit.u) === 'pass') continue
    return true
  }
  return false
}

function emptyResult(thresholdNote: string): IlluminanceResult {
  return {
    kind: 'illuminance',
    grid: { cols: 0, rows: 0, x0: 0, y0: 0, stepPx: 0, values: [], thresholds: [] },
    stats: {
      areaSqm: 0,
      cells: 0,
      avgLx: 0,
      minLx: 0,
      maxLx: 0,
      u0: 0,
      lpd: null,
      totalLoadW: 0,
      standardLx: 0,
      standardU0: 0,
      lpdLimit: 0,
      pass: false,
      compliantRatio: 0
    },
    rooms: [],
    legend: illuminanceLegend(),
    thresholdNote,
    disclaimer: ILLUMINANCE_DISCLAIMER
  }
}

interface ResolvedRoom {
  room: AnalysisRoom
  standard: ReturnType<typeof matchStandard>
  areaSqm: number
  cellIndices: number[]
  values: number[]
  loadW: number
}

/** 主入口：计算整层照度网格与房间统计。 */
export function computeIlluminance(input: IlluminanceInput): IlluminanceResult {
  const floorplan = input.floorplan || {}
  const scaleRatio = finite(floorplan.scaleRatio, NaN)
  if (!Number.isFinite(scaleRatio) || scaleRatio <= 0) {
    return emptyResult(SCALE_MISSING_NOTE)
  }

  const rooms = input.rooms || []
  const walls = input.walls || []
  const lights = input.lights || []
  const options = input.options || {}
  const gridStepM = finite(options.gridStepM, DEFAULT_GRID_STEP_M) || DEFAULT_GRID_STEP_M
  const workPlaneM = finite(options.workPlaneM, DEFAULT_WORK_PLANE_M) || DEFAULT_WORK_PLANE_M
  const maintenanceFactor =
    finite(options.maintenanceFactor, DEFAULT_MAINTENANCE_FACTOR) || DEFAULT_MAINTENANCE_FACTOR
  const ceilingHeight = finite(floorplan.ceilingHeight, DEFAULT_CEILING_HEIGHT_M) || DEFAULT_CEILING_HEIGHT_M

  // 无房间时用整幅外框作为唯一区域（按 other 标准）
  const fallbackFrame: AnalysisRoom | null =
    rooms.length === 0
      ? {
          id: '__frame__',
          name: '',
          roomType: null,
          rectX: 0,
          rectY: 0,
          rectW: finite(floorplan.imageWidth, 0),
          rectH: finite(floorplan.imageHeight, 0)
        }
      : null

  const activeRooms: AnalysisRoom[] = fallbackFrame ? [fallbackFrame] : rooms
  const bbox = roomsBbox(activeRooms)
  if (!bbox || bbox.w <= 0 || bbox.h <= 0) return emptyResult(SCALE_MISSING_NOTE)

  const stepPx = gridStepM * scaleRatio
  if (!(stepPx > 0)) return emptyResult(SCALE_MISSING_NOTE)

  const cols = Math.ceil(bbox.w / stepPx)
  const rows = Math.ceil(bbox.h / stepPx)

  const resolved: ResolvedRoom[] = activeRooms.map((room) => {
    const standard = matchStandard(room.name, room.roomType)
    const areaPx = roomAreaPx(room)
    const areaSqm =
      areaPx != null && areaPx / (scaleRatio * scaleRatio) > 0
        ? areaPx / (scaleRatio * scaleRatio)
        : finite(room.areaSqm, 0)
    return { room, standard, areaSqm, cellIndices: [], values: [], loadW: 0 }
  })

  const values: number[] = new Array(cols * rows).fill(-1)
  const thresholds: number[] = new Array(cols * rows).fill(0)

  // 灯归属：优先 roomId，否则按坐标落入房间
  const lightRoomIndex = new Map<string, number>()
  lights.forEach((light, idx) => {
    const byId = resolved.findIndex((r) => r.room.id === light.roomId)
    if (byId >= 0) {
      lightRoomIndex.set(String(idx), byId)
      return
    }
    const hit = pointInRooms(activeRooms, finite(light.x), finite(light.y))
    const byPos = hit ? resolved.findIndex((r) => r.room.id === hit.id) : -1
    if (byPos >= 0) lightRoomIndex.set(String(idx), byPos)
  })

  for (let j = 0; j < rows; j += 1) {
    for (let i = 0; i < cols; i += 1) {
      const px = bbox.x0 + (i + 0.5) * stepPx
      const py = bbox.y0 + (j + 0.5) * stepPx
      const room = pointInRooms(activeRooms, px, py)
      if (!room) continue
      const roomIdx = resolved.findIndex((r) => r.room.id === room.id)
      if (roomIdx < 0) continue
      const slot = j * cols + i
      let total = 0
      for (let li = 0; li < lights.length; li += 1) {
        const light = lights[li]
        if (isLineBlocked(walls, finite(light.x), finite(light.y), px, py, ceilingHeight, workPlaneM)) {
          continue
        }
        const dxM = (finite(light.x) - px) / scaleRatio
        const dyM = (finite(light.y) - py) / scaleRatio
        total += pointLightLx(
          finite(light.fluxLm, 0),
          maintenanceFactor,
          ceilingHeight - workPlaneM,
          dxM,
          dyM,
          finite(light.beamAngleDeg, 0)
        )
      }
      values[slot] = round1(total)
      thresholds[slot] = resolved[roomIdx].standard.lx
      resolved[roomIdx].cellIndices.push(slot)
      resolved[roomIdx].values.push(total)
    }
  }

  // 房间负载：归属该房间的灯功率和
  lights.forEach((light, idx) => {
    const roomIdx = lightRoomIndex.get(String(idx))
    if (roomIdx != null) resolved[roomIdx].loadW += finite(light.powerW, 0)
  })

  const roomStats: IlluminanceRoomStat[] = resolved.map((entry) => {
    const { room, standard, areaSqm } = entry
    const cells = entry.values.length
    const avg = cells > 0 ? entry.values.reduce((a, b) => a + b, 0) / cells : 0
    const min = cells > 0 ? Math.min(...entry.values) : 0
    const max = cells > 0 ? Math.max(...entry.values) : 0
    const u0 = avg > 0 ? min / avg : 0
    const loadW = round1(entry.loadW)
    const lpd = areaSqm > 0 ? entry.loadW / areaSqm : null

    const issues: string[] = []
    const avgR = round1(avg)
    const u0R = round2(u0)
    const lpdR = lpd == null ? null : round2(lpd)
    if (avgR < standard.lx) issues.push(`平均照度 ${avgR.toFixed(1)} lx < ${standard.lx} lx`)
    if (u0R < standard.u0) issues.push(`均匀度 U0 ${u0R.toFixed(2)} < ${standard.u0.toFixed(2)}`)
    if (lpdR != null && lpdR > standard.lpdLimit) {
      issues.push(`LPD ${lpdR.toFixed(2)} > ${standard.lpdLimit.toFixed(2)} W/㎡`)
    }
    const pass = avgR >= standard.lx && u0R >= standard.u0 && (lpdR == null || lpdR <= standard.lpdLimit)

    return {
      roomId: room.id,
      roomName: room.name || '未命名房间',
      roomType: standard.key,
      roomTypeName: standard.name,
      areaSqm: round2(areaSqm),
      cells,
      avgLx: avgR,
      minLx: round1(min),
      maxLx: round1(max),
      u0: u0R,
      standardLx: standard.lx,
      standardU0: standard.u0,
      lpdLimit: standard.lpdLimit,
      loadW,
      lpd: lpdR,
      pass,
      issues
    }
  })

  // 总体：面积加权标准值
  const totalArea = resolved.reduce((a, r) => a + r.areaSqm, 0)
  const totalLoad = resolved.reduce((a, r) => a + r.loadW, 0)
  let weightedLx = 0
  let weightedU0 = 0
  let weightedLpd = 0
  if (totalArea > 0) {
    for (const r of resolved) {
      weightedLx += r.areaSqm * r.standard.lx
      weightedU0 += r.areaSqm * r.standard.u0
      weightedLpd += r.areaSqm * r.standard.lpdLimit
    }
    weightedLx /= totalArea
    weightedU0 /= totalArea
    weightedLpd /= totalArea
  } else {
    const std = matchStandard()
    weightedLx = std.lx
    weightedU0 = std.u0
    weightedLpd = std.lpdLimit
  }

  const validValues = values.filter((v) => v >= 0)
  const cells = validValues.length
  const avg = cells > 0 ? validValues.reduce((a, b) => a + b, 0) / cells : 0
  const min = cells > 0 ? Math.min(...validValues) : 0
  const max = cells > 0 ? Math.max(...validValues) : 0
  const u0 = avg > 0 ? min / avg : 0
  const compliant = values.reduce((acc, v, idx) => acc + (v >= 0 && thresholds[idx] > 0 && v >= thresholds[idx] ? 1 : 0), 0)
  const compliantRatio = cells > 0 ? compliant / cells : 0

  const allRoomsPass = roomStats.every((r) => r.pass)
  const pass = allRoomsPass && round1(avg) >= round1(weightedLx)
  const lpd = totalArea > 0 ? totalLoad / totalArea : null

  const summary: IlluminanceSummary = {
    areaSqm: round2(totalArea),
    cells,
    avgLx: round1(avg),
    minLx: round1(min),
    maxLx: round1(max),
    u0: round2(u0),
    lpd: lpd == null ? null : round2(lpd),
    totalLoadW: round1(totalLoad),
    standardLx: round1(weightedLx),
    standardU0: round2(weightedU0),
    lpdLimit: round2(weightedLpd),
    pass,
    compliantRatio: round2(compliantRatio)
  }

  const legend: IlluminanceLegendItem[] = illuminanceLegend()

  return {
    kind: 'illuminance',
    grid: { cols, rows, x0: bbox.x0, y0: bbox.y0, stepPx, values, thresholds },
    stats: summary,
    rooms: roomStats,
    legend,
    thresholdNote: ILLUMINANCE_THRESHOLD_NOTE,
    disclaimer: ILLUMINANCE_DISCLAIMER
  }
}
