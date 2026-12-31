/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 设计器数据 → 内核输入适配器
 *
 * 优先级口径（规格 B5）：
 * - 灯具参数：item.params（有效数字 >0）> item.lightingDefaults（产品默认）> FALLBACK_LAMP；
 * - 所有解析对 null / NaN / 字符串数字健壮（Number.isFinite 校验）；
 * - 仅已放置（posX/posY 非空）的点位进入对应内核输入。
 */

import type {
  AnalysisFloorplan,
  AnalysisLight,
  AnalysisRoom,
  AnalysisWall,
  CircuitItemInput,
  CircuitType,
  IlluminanceInput,
  LightingDefaults,
  ResolvedLampParams,
  WifiInput,
  AnalysisPointParams
} from './types'
import { classifyCircuitType } from './circuits'

/** 适配器消费的设计器点位（宽松结构，字段均可缺）。 */
export interface DesignerItemLike {
  id: string
  productName?: string | null
  name?: string | null
  roomId?: string | null
  roomName?: string | null
  pointType?: number | null
  deviceDomain?: string | null
  posX?: number | string | null
  posY?: number | string | null
  params?: AnalysisPointParams | null
  lightingDefaults?: LightingDefaults | null
  circuitType?: CircuitType | null
  powerW?: number | null
}

/** 灯具兜底参数（产品与点位都未给值时使用）。 */
export const FALLBACK_LAMP = { fluxLm: 800, powerW: 12, beamAngleDeg: 120 }

export type AdapterPointType = 'lighting' | 'socket' | 'ac' | 'ap' | 'other'

function toFiniteNumber(v: unknown): number | undefined {
  if (v == null) return undefined
  const n = typeof v === 'number' ? v : Number(v)
  return Number.isFinite(n) ? n : undefined
}

function undef(v: string | null | undefined): string | undefined {
  return v == null ? undefined : v
}

/** 点位类型推断（含 AP 识别）。 */
export function classifyPointType(item: DesignerItemLike): AdapterPointType {
  const pt = item.pointType
  if (pt === 1) return 'lighting'
  if (pt === 3) return 'socket'
  if (pt === 6) return 'ac'
  if (pt === 9) return 'ap'
  const domain = (item.deviceDomain || '').trim().toLowerCase()
  if (domain === 'light') return 'lighting'
  if (domain === 'climate') return 'ac'
  const text = `${item.productName || ''} ${item.name || ''}`.trim()
  if (text.includes('空调')) return 'ac'
  if (text.includes('插座')) return 'socket'
  if (text.includes('AP') || text.includes('路由') || text.includes('网关')) return 'ap'
  if (text.includes('灯') || text.includes('照明')) return 'lighting'
  return 'other'
}

export function isLampItem(item: DesignerItemLike): boolean {
  return classifyPointType(item) === 'lighting'
}

export function isApItem(item: DesignerItemLike): boolean {
  return classifyPointType(item) === 'ap'
}

function validPositive(n: number | undefined): number | undefined {
  return n != null && Number.isFinite(n) && n > 0 ? n : undefined
}

/**
 * 解析灯具参数。优先级：params > lightingDefaults > fallback。
 * 非灯具点位也返回兜底值（内核不使用，但保证字段完整）。
 */
export function resolveLampParams(item: DesignerItemLike): ResolvedLampParams {
  const params = item.params || {}
  const defaults = item.lightingDefaults || {}

  const fluxParams = validPositive(toFiniteNumber(params.fluxLm))
  const fluxDefault = validPositive(toFiniteNumber(defaults.fluxLm))
  const powerParams = validPositive(toFiniteNumber(params.powerW))
  const powerDefault = validPositive(toFiniteNumber(defaults.powerW))
  const beamParams = validPositive(toFiniteNumber(params.beamAngleDeg))
  const beamDefault = validPositive(toFiniteNumber(defaults.beamAngleDeg))
  const cctParams = toFiniteNumber(params.colorTempK)
  const cctDefault = toFiniteNumber(defaults.colorTempK)

  const fromParams = fluxParams != null || powerParams != null || beamParams != null
  const fromProduct = !fromParams && (fluxDefault != null || powerDefault != null || beamDefault != null)

  return {
    isLamp: isLampItem(item),
    fluxLm: fluxParams ?? fluxDefault ?? FALLBACK_LAMP.fluxLm,
    powerW: powerParams ?? powerDefault ?? FALLBACK_LAMP.powerW,
    beamAngleDeg: beamParams ?? beamDefault ?? FALLBACK_LAMP.beamAngleDeg,
    colorTempK: cctParams ?? cctDefault,
    source: fromParams ? 'params' : fromProduct ? 'product' : 'fallback'
  }
}

/** 解析 AP 参数；默认 2.4G / 20 dBm / 自动信道 / 0 dBi 增益。 */
export function resolveApParams(item: DesignerItemLike): {
  band: '2.4' | '5'
  txPowerDbm: number
  channel: number | null
  antennaGainDbi: number
} {
  const params = item.params || {}
  const band = params.band === '5' ? '5' : '2.4'
  const tx = toFiniteNumber(params.txPowerDbm)
  const channel = toFiniteNumber(params.channel)
  const gain = toFiniteNumber(params.antennaGainDbi)
  return {
    band,
    txPowerDbm: tx != null && tx > 0 ? tx : 20,
    channel: channel != null ? channel : null,
    antennaGainDbi: gain != null ? gain : 0
  }
}

function isPlaced(item: DesignerItemLike): boolean {
  return toFiniteNumber(item.posX) != null && toFiniteNumber(item.posY) != null
}

/** 构建照度模拟输入。 */
export function buildIlluminanceInput(
  floorplan: AnalysisFloorplan,
  rooms: AnalysisRoom[],
  walls: AnalysisWall[],
  items: DesignerItemLike[],
  options?: IlluminanceInput['options']
): IlluminanceInput {
  const lights: AnalysisLight[] = []
  for (const item of items) {
    if (!isPlaced(item) || !isLampItem(item)) continue
    const resolved = resolveLampParams(item)
    lights.push({
      id: item.id,
      x: toFiniteNumber(item.posX) as number,
      y: toFiniteNumber(item.posY) as number,
      roomId: item.roomId ?? null,
      fluxLm: resolved.fluxLm,
      powerW: resolved.powerW,
      beamAngleDeg: resolved.beamAngleDeg,
      colorTempK: resolved.colorTempK
    })
  }
  return { floorplan, rooms, walls, lights, options }
}

/** 构建 WiFi 热力输入。 */
export function buildWifiInput(
  floorplan: AnalysisFloorplan,
  rooms: AnalysisRoom[],
  walls: AnalysisWall[],
  items: DesignerItemLike[],
  options?: WifiInput['options']
): WifiInput {
  const aps = []
  for (const item of items) {
    if (!isPlaced(item) || !isApItem(item)) continue
    const ap = resolveApParams(item)
    aps.push({
      id: item.id,
      name: undef(item.productName || item.name),
      x: toFiniteNumber(item.posX) as number,
      y: toFiniteNumber(item.posY) as number,
      roomId: item.roomId ?? null,
      band: ap.band,
      txPowerDbm: ap.txPowerDbm,
      channel: ap.channel,
      antennaGainDbi: ap.antennaGainDbi
    })
  }
  return { floorplan, rooms, walls, aps, options }
}

/** 构建回路规划输入；rooms 用于补全房间名。 */
export function buildCircuitItems(
  items: DesignerItemLike[],
  rooms?: AnalysisRoom[]
): CircuitItemInput[] {
  const roomNameById = new Map<string, string>()
  for (const room of rooms || []) {
    if (room.id) roomNameById.set(room.id, room.name || '')
  }
  const result: CircuitItemInput[] = []
  for (const item of items) {
    if (!isPlaced(item)) continue
    const type = classifyCircuitType({
      id: item.id,
      productName: undef(item.productName || item.name),
      roomId: item.roomId,
      pointType: item.pointType,
      deviceDomain: item.deviceDomain,
      circuitType: item.circuitType
    })
    if (!type) continue
    let powerW: number | null | undefined
    if (type === 'lighting') {
      powerW = resolveLampParams(item).powerW
    } else {
      const named = validPositive(toFiniteNumber(item.params?.powerW ?? item.powerW))
      powerW = named ?? undefined
    }
    result.push({
      id: item.id,
      productName: undef(item.productName || item.name),
      roomId: item.roomId ?? null,
      roomName: undef(item.roomName || roomNameById.get(item.roomId || '')),
      pointType: item.pointType ?? null,
      deviceDomain: item.deviceDomain ?? null,
      powerW: powerW ?? null,
      circuitType: item.circuitType ?? null
    })
  }
  return result
}
