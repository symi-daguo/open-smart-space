/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— WiFi 热力图（ITU-R P.1238-12 对数距离模型）
 *
 * 计算口径（规格 B3）：
 * - PL(d) = 20·log10(f_MHz) + 10·n·log10(d_m) + L_f - 28；
 * - 穿越墙体/门窗按材质累加衰减 dB；开门/洞 0 dB；
 * - RSSI = 发射功率 + 天线增益 - PL - Σ衰减；多 AP 取最大值；
 * - 信道贪心分配（2.4G 非重叠 1/6/11，5G 非重叠清单），近距离同信道标记冲突；
 * - 覆盖率 / 弱房间 / AP 数建议与图例、免责声明。
 *
 * 纯函数：不读随机数、不读系统时间。
 */

import type {
  AnalysisAp,
  AnalysisRoom,
  AnalysisWall,
  WifiChannelAdvice,
  WifiInput,
  WifiLegendItem,
  WifiResult,
  WifiRoomStat,
  WifiSummary
} from './types'
import {
  WIFI_FREQUENCY_MHZ,
  WIFI_PATH_LOSS_EXPONENT,
  WIFI_FIXED_LOSS_DB,
  WIFI_CHANNELS_24,
  WIFI_CHANNELS_5,
  WIFI_CONFLICT_DIST_M,
  wallAttenuationDb,
  DOOR_DEFAULT_MATERIAL,
  WINDOW_DEFAULT_MATERIAL,
  type WifiBand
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
import { wifiLegend } from './colorScale'

const DEFAULT_GRID_STEP_M = 0.5
const DEFAULT_THRESHOLD_DBM = -75
const GOOD_DBM = -65
const AREA_PER_AP_SQM = 60

export const WIFI_DISCLAIMER =
  '本结果基于 ITU-R P.1238-12 对数距离模型与墙/门窗衰减估算，未含家具、人体、同频干扰与设备天线方向图；不作为无线覆盖验收依据，现场实施前请做实测勘测。'

const SCALE_MISSING_NOTE = '请先标定比例尺'

const round1 = (v: number): number => Math.round(v * 10) / 10
const round2 = (v: number): number => Math.round(v * 100) / 100

/**
 * 对数距离路径损耗（dB）。d_m 下限取 1 m，避免近距离对数发散。
 * 暴露给单测核对公式：1 m 处 PL = 20·log10(f) - 28。
 */
export function pathLossDb(band: WifiBand, distM: number, exponent?: number): number {
  const f = WIFI_FREQUENCY_MHZ[band]
  const n = exponent ?? WIFI_PATH_LOSS_EXPONENT[band]
  const d = Math.max(distM, 1)
  // ITU-R P.1238 位置通用模型：L = 20·log10(f_MHz) + N·log10(d_m) + L_f - 28
  // N 为距离功率损耗系数（dB/十倍距离，2.4G=28、5G=30），只作用一次 log10(d)，不再额外乘 10
  return 20 * Math.log10(f) + n * Math.log10(d) + WIFI_FIXED_LOSS_DB - 28
}

/** 开口命中后的衰减 dB：门开/洞 0；门关/窗按材质；未命中开口按墙体材质。 */
function openingAttenuation(band: WifiBand, wall: AnalysisWall, u: number): number {
  const openings = wall.openings || []
  const length = wallLengthPx(wall)
  if (length <= 0) return wallAttenuationDb(band, wall.material)
  for (const op of openings) {
    const center = finite(op.offsetRatio, 0.5)
    const halfRatio = finite(op.widthPx) / 2 / length
    if (Math.abs(u - center) > halfRatio) continue
    const type = op.openingType
    if (type === 1) {
      const open =
        op.deviceId != null && op.open != null ? op.open === true : op.manualState === 1
      if (open) return 0
      return wallAttenuationDb(band, op.material || DOOR_DEFAULT_MATERIAL)
    }
    if (type === 2) return wallAttenuationDb(band, op.material || WINDOW_DEFAULT_MATERIAL)
    return 0 // 洞
  }
  return wallAttenuationDb(band, wall.material || 'drywall')
}

/** AP → 格点路径上的累计墙/门窗衰减 dB。 */
function pathAttenuation(
  band: WifiBand,
  walls: AnalysisWall[],
  x1: number,
  y1: number,
  x2: number,
  y2: number
): number {
  let sum = 0
  for (const wall of walls) {
    const { x1: wx1, y1: wy1, x2: wx2, y2: wy2 } = wallEndpoints(wall)
    const hit = segmentIntersect(x1, y1, x2, y2, wx1, wy1, wx2, wy2)
    if (!hit) continue
    sum += openingAttenuation(band, wall, hit.u)
  }
  return sum
}

/** AP 间水平距离（米）。 */
function distanceM(a: AnalysisAp, b: AnalysisAp, scaleRatio: number): number {
  return Math.hypot(finite(a.x) - finite(b.x), finite(a.y) - finite(b.y)) / scaleRatio
}

function channelList(band: WifiBand): number[] {
  return band === '2.4' ? [...WIFI_CHANNELS_24] : [...WIFI_CHANNELS_5]
}

/** 信道贪心分配 + 同信道近距离冲突标记。 */
function planChannels(aps: AnalysisAp[], scaleRatio: number): WifiChannelAdvice[] {
  const assigned: { ap: AnalysisAp; channel: number; band: WifiBand }[] = []
  const advices: WifiChannelAdvice[] = []

  for (const ap of aps) {
    const band = ap.band
    const list = channelList(band)
    let recommended: number
    if (ap.channel != null && Number.isFinite(ap.channel)) {
      recommended = ap.channel
    } else {
      let best = list[0]
      let bestCost = Infinity
      for (const ch of list) {
        let cost = 0
        for (const prev of assigned) {
          if (prev.band === band && prev.channel === ch) {
            cost += 1 / (distanceM(ap, prev.ap, scaleRatio) ** 2 + 1)
          }
        }
        if (cost < bestCost || (cost === bestCost && ch < best)) {
          bestCost = cost
          best = ch
        }
      }
      recommended = best
    }
    assigned.push({ ap, channel: recommended, band })
    advices.push({
      apId: ap.id,
      name: ap.name,
      band,
      currentChannel: ap.channel ?? null,
      recommendedChannel: recommended,
      conflict: false
    })
  }

  // 冲突：同频段同信道且距离小于阈值
  const conflictDist = WIFI_CONFLICT_DIST_M
  for (let i = 0; i < advices.length; i += 1) {
    for (let j = i + 1; j < advices.length; j += 1) {
      const a = advices[i]
      const b = advices[j]
      if (a.band !== b.band || a.recommendedChannel !== b.recommendedChannel) continue
      const dist = distanceM(aps[i], aps[j], scaleRatio)
      if (dist < conflictDist[a.band]) {
        a.conflict = true
        b.conflict = true
      }
    }
  }
  return advices
}

/** AP 数量建议（独立纯函数，供单测核对）。 */
export function suggestApCount(
  areaSqm: number,
  current: number,
  coveragePct: number
): { recommended: number; reason: string } {
  const base = Math.max(1, Math.ceil(areaSqm / AREA_PER_AP_SQM))
  if (current === 0) {
    return {
      recommended: base,
      reason: `按 ${AREA_PER_AP_SQM}㎡/AP 估算，建议部署 ${base} 台 AP`
    }
  }
  if (coveragePct < 0.95) {
    const added = Math.ceil((95 - coveragePct * 100) / 20)
    const recommended = Math.max(base, current + added)
    return {
      recommended,
      reason: `当前覆盖率 ${(coveragePct * 100).toFixed(1)}% < 95%，建议补充 ${recommended - current} 台 AP`
    }
  }
  return {
    recommended: current,
    reason: `当前覆盖率 ${(coveragePct * 100).toFixed(1)}%，${current} 台 AP 满足覆盖要求`
  }
}

function emptyResult(thresholdNote: string): WifiResult {
  return {
    kind: 'wifi',
    grid: { cols: 0, rows: 0, x0: 0, y0: 0, stepPx: 0, values: [] },
    stats: {
      areaSqm: 0,
      cells: 0,
      avgDbm: 0,
      minDbm: 0,
      maxDbm: 0,
      coveragePct: 0,
      goodPct: 0,
      thresholdDbm: DEFAULT_THRESHOLD_DBM,
      weakAreaSqm: 0
    },
    rooms: [],
    channelPlan: [],
    weakRooms: [],
    apCountSuggestion: { recommended: 1, current: 0, reason: thresholdNote },
    legend: wifiLegend(),
    disclaimer: WIFI_DISCLAIMER
  }
}

interface ResolvedRoom {
  room: AnalysisRoom
  areaSqm: number
  values: number[]
}

/** 主入口：计算整层 WiFi 网格、房间统计、信道与 AP 建议。 */
export function computeWifi(input: WifiInput): WifiResult {
  const floorplan = input.floorplan || {}
  const scaleRatio = finite(floorplan.scaleRatio, NaN)
  if (!Number.isFinite(scaleRatio) || scaleRatio <= 0) {
    return emptyResult(SCALE_MISSING_NOTE)
  }

  const rooms = input.rooms || []
  const walls = input.walls || []
  const aps = input.aps || []
  const options = input.options || {}
  const gridStepM = finite(options.gridStepM, DEFAULT_GRID_STEP_M) || DEFAULT_GRID_STEP_M
  const thresholdDbm = finite(options.thresholdDbm, DEFAULT_THRESHOLD_DBM) || DEFAULT_THRESHOLD_DBM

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
    const areaPx = roomAreaPx(room)
    const areaSqm =
      areaPx != null && areaPx / (scaleRatio * scaleRatio) > 0
        ? areaPx / (scaleRatio * scaleRatio)
        : finite(room.areaSqm, 0)
    return { room, areaSqm, values: [] }
  })

  const values: number[] = new Array(cols * rows).fill(-999)

  for (let j = 0; j < rows; j += 1) {
    for (let i = 0; i < cols; i += 1) {
      const px = bbox.x0 + (i + 0.5) * stepPx
      const py = bbox.y0 + (j + 0.5) * stepPx
      const room = pointInRooms(activeRooms, px, py)
      if (!room) continue
      const roomIdx = resolved.findIndex((r) => r.room.id === room.id)
      if (roomIdx < 0) continue
      let best = -999
      for (const ap of aps) {
        const dxM = (finite(ap.x) - px) / scaleRatio
        const dyM = (finite(ap.y) - py) / scaleRatio
        const distM = Math.sqrt(dxM * dxM + dyM * dyM)
        const pl = pathLossDb(ap.band, distM)
        const att = pathAttenuation(ap.band, walls, finite(ap.x), finite(ap.y), px, py)
        const rssi = finite(ap.txPowerDbm, 20) + finite(ap.antennaGainDbi, 0) - pl - att
        if (rssi > best) best = rssi
      }
      const slot = j * cols + i
      values[slot] = round1(best)
      resolved[roomIdx].values.push(best)
    }
  }

  const roomStats: WifiRoomStat[] = resolved.map((entry) => {
    const cells = entry.values.length
    const avg = cells > 0 ? entry.values.reduce((a, b) => a + b, 0) / cells : -999
    const min = cells > 0 ? Math.min(...entry.values) : -999
    const max = cells > 0 ? Math.max(...entry.values) : -999
    const covered = entry.values.filter((v) => v >= thresholdDbm).length
    const coveragePct = cells > 0 ? covered / cells : 0
    const weak = avg < thresholdDbm || coveragePct < 0.8
    return {
      roomId: entry.room.id,
      roomName: entry.room.name || '未命名房间',
      areaSqm: round2(entry.areaSqm),
      cells,
      avgDbm: round1(avg),
      minDbm: round1(min),
      maxDbm: round1(max),
      coveragePct: round2(coveragePct),
      weak
    }
  })

  const validValues = values.filter((v) => v > -999)
  const cells = validValues.length
  const avg = cells > 0 ? validValues.reduce((a, b) => a + b, 0) / cells : 0
  const min = cells > 0 ? Math.min(...validValues) : 0
  const max = cells > 0 ? Math.max(...validValues) : 0
  const covered = validValues.filter((v) => v >= thresholdDbm).length
  const good = validValues.filter((v) => v >= GOOD_DBM).length
  const coveragePct = cells > 0 ? covered / cells : 0
  const goodPct = cells > 0 ? good / cells : 0
  const weakCells = validValues.filter((v) => v < thresholdDbm).length
  const weakAreaSqm = weakCells * gridStepM * gridStepM

  const totalArea = resolved.reduce((a, r) => a + r.areaSqm, 0)
  const channelPlan = planChannels(aps, scaleRatio)
  const weakRooms = roomStats
    .filter((r) => r.weak)
    .map((r) => ({ roomId: r.roomId, roomName: r.roomName, avgDbm: r.avgDbm, coveragePct: r.coveragePct }))
  const count = suggestApCount(totalArea, aps.length, coveragePct)

  const summary: WifiSummary = {
    areaSqm: round2(totalArea),
    cells,
    avgDbm: round1(avg),
    minDbm: round1(min),
    maxDbm: round1(max),
    coveragePct: round2(coveragePct),
    goodPct: round2(goodPct),
    thresholdDbm,
    weakAreaSqm: round2(weakAreaSqm)
  }

  const legend: WifiLegendItem[] = wifiLegend()

  return {
    kind: 'wifi',
    grid: { cols, rows, x0: bbox.x0, y0: bbox.y0, stepPx, values },
    stats: summary,
    rooms: roomStats,
    channelPlan,
    weakRooms,
    apCountSuggestion: { recommended: count.recommended, current: aps.length, reason: count.reason },
    legend,
    disclaimer: WIFI_DISCLAIMER
  }
}
