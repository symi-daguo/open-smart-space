/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 统一导出入口
 *
 * UI 只从 `./analysis` 或 `./analysis/client` 导入；内核纯函数、适配器、
 * Worker 封装与公共类型在此聚合，避免散落引用内部模块。
 */

export * from './types'

export {
  ILLUMINANCE_STANDARDS,
  STANDARD_BASIS,
  ALL_STANDARD_OPTIONS,
  matchStandard,
  getStandard,
  standardOfRoom,
  WIFI_FREQUENCY_MHZ,
  WIFI_PATH_LOSS_EXPONENT,
  WIFI_FIXED_LOSS_DB,
  WIFI_CHANNELS_24,
  WIFI_CHANNELS_5,
  WIFI_CONFLICT_DIST_M,
  WALL_ATTENUATION_DB,
  wallAttenuationDb,
  DEFAULT_CEILING_HEIGHT_M,
  DEFAULT_MAINTENANCE_FACTOR
} from './standards'
export type { IlluminanceStandard, WifiBand } from './standards'

export {
  finite,
  roomRect,
  polygonAreaPx,
  roomAreaPx,
  pointInPolygon,
  pointInRoom,
  pointInRooms,
  wallEndpoints,
  wallLengthPx,
  segmentIntersect,
  roomsBbox
} from './geometry'
export type { Point, SegmentHit } from './geometry'

export {
  illuminanceLegend,
  illuminanceColor,
  wifiLegend,
  wifiColor
} from './colorScale'

export {
  computeIlluminance,
  pointLightLx,
  isLineBlocked,
  ILLUMINANCE_THRESHOLD_NOTE,
  ILLUMINANCE_DISCLAIMER
} from './illuminance'

export {
  computeWifi,
  pathLossDb,
  suggestApCount,
  WIFI_DISCLAIMER
} from './wifi'

export {
  computeCircuits,
  classifyCircuitType,
  capacityWFor,
  splitCircuit,
  mergeCircuits,
  moveCircuitItem,
  renameCircuit,
  updateCircuitBreaker,
  recomputeAll,
  CIRCUIT_DISCLAIMER
} from './circuits'

export {
  FALLBACK_LAMP,
  classifyPointType,
  isLampItem,
  isApItem,
  resolveLampParams,
  resolveApParams,
  buildIlluminanceInput,
  buildWifiInput,
  buildCircuitItems
} from './adapters'
export type { DesignerItemLike, AdapterPointType } from './adapters'

export { runIlluminance, runWifi, terminateAnalysisWorker } from './client'
export type { AnalysisWorkerKind, AnalysisWorkerRequest, AnalysisWorkerReply } from './worker'
