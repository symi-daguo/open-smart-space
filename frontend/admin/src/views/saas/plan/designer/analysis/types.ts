/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 方案设计专业增强：计算内核公共类型（v1.0.13）
 *
 * 这里只有类型与注释，没有运行逻辑。Worker、纯函数内核、设计器 UI、单元测试
 * 共用这一份契约 —— 任何一边改字段都要同步改这里，避免三处各写一份。
 *
 * 坐标系约定：除带 M 后缀的字段外，几何坐标一律是户型图**原图像素**；
 * 米制换算只在内核里按 floorplan.scaleRatio（像素/米）做一次。
 */

export type CircuitType = 'lighting' | 'socket' | 'ac'

/** 点位级专业参数（plan_item.params_json）；只填与当前点位有关的键 */
export interface AnalysisPointParams {
  /** 光通量 lm */
  fluxLm?: number
  /** 功率 W */
  powerW?: number
  /** 光束角（全角，度） */
  beamAngleDeg?: number
  /** 色温 K */
  colorTempK?: number
  /** AP 发射功率 dBm */
  txPowerDbm?: number
  /** AP 频段 */
  band?: '2.4' | '5'
  /** AP 信道；空 = 自动建议 */
  channel?: number | null
  /** AP 天线增益 dBi */
  antennaGainDbi?: number
}

/** 设备库产品提供的照明默认参数（prd_product.light_flux_lm / power_w / beam_angle_deg / color_temp_k） */
export interface LightingDefaults {
  fluxLm?: number | null
  powerW?: number | null
  beamAngleDeg?: number | null
  colorTempK?: number | null
}

/** 内核消费的房间（与 DesignerRoom 结构兼容） */
export interface AnalysisRoom {
  id: string
  name?: string
  shapeType?: number
  rectX?: number | null
  rectY?: number | null
  rectW?: number | null
  rectH?: number | null
  polygon?: { x: number; y: number }[] | null
  areaSqm?: number | null
  /** 房间功能类型（照明标准 key）；空时按房间名自动匹配 */
  roomType?: string | null
}

export interface AnalysisOpening {
  openingType?: number
  offsetRatio?: number
  widthPx?: number
  material?: string | null
  deviceId?: number | string | null
  /** 0 关 / 1 开（后端语义：1 = 开） */
  manualState?: number | null
  /** 后端按门磁/手动算好的当前开合；有 deviceId 时以它为准 */
  open?: boolean
  heightM?: number | null
}

export interface AnalysisWall {
  id?: string
  x1: number
  y1: number
  x2: number
  y2: number
  material?: string
  wallType?: number
  heightM?: number | null
  openings?: AnalysisOpening[]
}

export interface AnalysisFloorplan {
  id?: string
  name?: string
  scaleRatio?: number | null
  ceilingHeight?: number | null
  imageWidth?: number | null
  imageHeight?: number | null
}

/** 内核消费的灯具（已由 adapters 解析出最终参数） */
export interface AnalysisLight {
  id: string
  x: number
  y: number
  roomId?: string | null
  fluxLm: number
  powerW: number
  beamAngleDeg: number
  colorTempK?: number
}

/** 内核消费的 AP（已由 adapters 解析出最终参数） */
export interface AnalysisAp {
  id: string
  name?: string
  x: number
  y: number
  roomId?: string | null
  band: '2.4' | '5'
  txPowerDbm: number
  channel?: number | null
  antennaGainDbi?: number
}

// ==================== 照度模拟 ====================

export interface IlluminanceOptions {
  /** 网格步长（米），默认 0.25 */
  gridStepM?: number
  /** 计算平面高度（米），默认 0.75 */
  workPlaneM?: number
  /** 维护系数，默认 0.8 */
  maintenanceFactor?: number
}

export interface IlluminanceInput {
  floorplan: AnalysisFloorplan
  rooms: AnalysisRoom[]
  walls: AnalysisWall[]
  lights: AnalysisLight[]
  options?: IlluminanceOptions
}

export interface IlluminanceRoomStat {
  roomId: string
  roomName: string
  roomType: string
  roomTypeName: string
  areaSqm: number
  cells: number
  avgLx: number
  minLx: number
  maxLx: number
  u0: number
  standardLx: number
  standardU0: number
  lpdLimit: number
  loadW: number
  lpd: number | null
  pass: boolean
  issues: string[]
}

export interface IlluminanceLegendItem {
  /** 色带区间下界（含） */
  value: number
  label: string
  color: string
}

export interface IlluminanceGrid {
  cols: number
  rows: number
  x0: number
  y0: number
  stepPx: number
  /** 每个网格中心照度 lx；不在任何房间内为 -1 */
  values: number[]
  /** 每个网格对应房间的标准照度 lx；无数据为 0（用于不达标区域高亮） */
  thresholds: number[]
}

export interface IlluminanceSummary {
  areaSqm: number
  cells: number
  avgLx: number
  minLx: number
  maxLx: number
  u0: number
  lpd: number | null
  totalLoadW: number
  standardLx: number
  standardU0: number
  lpdLimit: number
  pass: boolean
  /** 达到所在房间标准照度的网格占比 0~1 */
  compliantRatio: number
}

export interface IlluminanceResult {
  kind: 'illuminance'
  grid: IlluminanceGrid
  stats: IlluminanceSummary
  rooms: IlluminanceRoomStat[]
  legend: IlluminanceLegendItem[]
  /** 不达标判定阈值说明（供图例/报告展示） */
  thresholdNote: string
  disclaimer: string
  elapsedMs?: number
}

// ==================== WiFi 热力图 ====================

export interface WifiOptions {
  /** 网格步长（米），默认 0.5 */
  gridStepM?: number
  /** 可用覆盖阈值 dBm，默认 -75 */
  thresholdDbm?: number
}

export interface WifiInput {
  floorplan: AnalysisFloorplan
  rooms: AnalysisRoom[]
  walls: AnalysisWall[]
  aps: AnalysisAp[]
  options?: WifiOptions
}

export interface WifiRoomStat {
  roomId: string
  roomName: string
  areaSqm: number
  cells: number
  avgDbm: number
  minDbm: number
  maxDbm: number
  /** RSSI ≥ thresholdDbm 的网格占比 0~1 */
  coveragePct: number
  weak: boolean
}

export interface WifiGrid {
  cols: number
  rows: number
  x0: number
  y0: number
  stepPx: number
  /** 每个网格中心 RSSI dBm；不在任何房间内为 -999 */
  values: number[]
}

export interface WifiLegendItem {
  minDbm: number
  maxDbm: number
  label: string
  color: string
}

export interface WifiChannelAdvice {
  apId: string
  name?: string
  band: '2.4' | '5'
  currentChannel?: number | null
  recommendedChannel: number
  conflict: boolean
}

export interface WifiApCountSuggestion {
  recommended: number
  current: number
  reason: string
}

export interface WifiSummary {
  areaSqm: number
  cells: number
  avgDbm: number
  minDbm: number
  maxDbm: number
  /** RSSI ≥ thresholdDbm 的网格占比 0~1 */
  coveragePct: number
  /** RSSI ≥ -65 dBm 的网格占比 0~1 */
  goodPct: number
  thresholdDbm: number
  weakAreaSqm: number
}

export interface WifiResult {
  kind: 'wifi'
  grid: WifiGrid
  stats: WifiSummary
  rooms: WifiRoomStat[]
  channelPlan: WifiChannelAdvice[]
  weakRooms: { roomId: string; roomName: string; avgDbm: number; coveragePct: number }[]
  apCountSuggestion: WifiApCountSuggestion
  legend: WifiLegendItem[]
  disclaimer: string
  elapsedMs?: number
}

// ==================== 自动回路规划 ====================

export interface CircuitItemInput {
  id: string
  productName?: string
  roomId?: string | null
  roomName?: string
  pointType?: number | null
  deviceDomain?: string | null
  /** 已知功率（W）；空时按类型默认功率兜底 */
  powerW?: number | null
  /** 显式指定回路类型；空时按 pointType / domain / 名称推断 */
  circuitType?: CircuitType | null
}

export interface CircuitPlanOptions {
  /** 降额系数，默认 0.8（80% 降额） */
  derate?: number
  /** 电压 V，默认 220 */
  voltage?: number
  /** 各类型断路器额定电流 A（默认 lighting 10 / socket 16 / ac 20） */
  breakers?: Partial<Record<CircuitType, number>>
  /** 各类型单回路最大点位数（默认 lighting 16 / socket 8 / ac 1） */
  maxPoints?: Partial<Record<CircuitType, number>>
  /** 各类型无参数时的默认负载 W（默认 lighting 12 / socket 100 / ac 1500） */
  defaultWatt?: Partial<Record<CircuitType, number>>
}

export interface Circuit {
  id: string
  code: string
  name: string
  type: CircuitType
  typeName: string
  breakerA: number
  maxPoints: number
  roomIds: string[]
  roomNames: string[]
  itemIds: string[]
  loadW: number
  /** 0.8 × 电压 × 额定电流 */
  capacityW: number
  /** loadW / capacityW × 100，保留 1 位小数 */
  usagePct: number
  overloaded: boolean
  issues: string[]
}

export interface CircuitSkippedItem {
  id: string
  productName?: string
  reason: string
}

export interface CircuitPlanSummary {
  lightingLoadW: number
  socketLoadW: number
  acLoadW: number
  totalLoadW: number
  circuitCount: number
  overloadedCount: number
}

export interface CircuitPlanResult {
  circuits: Circuit[]
  skipped: CircuitSkippedItem[]
  summary: CircuitPlanSummary
  derate: number
  voltage: number
  breakers: Record<CircuitType, number>
  maxPoints: Record<CircuitType, number>
  disclaimer: string
}

/** 落到 plan_main.analysis_json 的分析元数据（按楼层 id 分桶） */
export type AnalysisMeta = {
  circuits?: Record<string, Circuit[]>
  dimensions?: Record<string, DimensionAnnotation[]>
}

/** 尺寸标注（像素坐标） */
export interface DimensionAnnotation {
  id: string
  x1: number
  y1: number
  x2: number
  y2: number
}

/** 设备点位级参数解析结果（adapters.resolveLampParams） */
export interface ResolvedLampParams {
  isLamp: boolean
  fluxLm: number
  powerW: number
  beamAngleDeg: number
  colorTempK?: number
  source: 'params' | 'product' | 'fallback'
}