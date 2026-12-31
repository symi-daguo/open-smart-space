/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 照度 / WiFi 色带与图例
 *
 * 色带与图例由内核固定产出，画布叠加层与 PDF 报告共用同一套颜色与文案，
 * 避免两处各画一套导致图例与实际填色对不上。
 */

import type { IlluminanceLegendItem, WifiLegendItem } from './types'

/** 照度色带：上界 lx（含）；最后一条上界 Infinity。 */
const ILLUMINANCE_BANDS: { max: number; label: string; color: string }[] = [
  { max: 50, label: '0–50 lx', color: '#1e3a8a' },
  { max: 100, label: '50–100 lx', color: '#2563eb' },
  { max: 150, label: '100–150 lx', color: '#10b981' },
  { max: 200, label: '150–200 lx', color: '#84cc16' },
  { max: 300, label: '200–300 lx', color: '#eab308' },
  { max: 500, label: '300–500 lx', color: '#f97316' },
  { max: 750, label: '500–750 lx', color: '#dc2626' },
  { max: Infinity, label: '≥750 lx', color: '#7f1d1d' }
]

/** 照度图例（低到高）。 */
export function illuminanceLegend(): IlluminanceLegendItem[] {
  return ILLUMINANCE_BANDS.map((band, idx) => ({
    value: idx === 0 ? 0 : ILLUMINANCE_BANDS[idx - 1].max,
    label: band.label,
    color: band.color
  }))
}

/** 按照度取色带颜色；负值/无效不入色带。 */
export function illuminanceColor(lx: number): string {
  for (const band of ILLUMINANCE_BANDS) {
    if (lx <= band.max) return band.color
  }
  return ILLUMINANCE_BANDS[ILLUMINANCE_BANDS.length - 1].color
}

/**
 * WiFi 色带：minDbm / maxDbm 为区间闭端点（含），legend 高到低排列。
 * 区间：≥-50 强；-50~-60 良好；-60~-70 中；-70~-80 弱；<-80 差。
 */
const WIFI_BANDS: { min: number; max: number; label: string; color: string }[] = [
  { min: -50, max: Infinity, label: '强', color: '#16a34a' },
  { min: -60, max: -50, label: '良好', color: '#84cc16' },
  { min: -70, max: -60, label: '中', color: '#eab308' },
  { min: -80, max: -70, label: '弱', color: '#f97316' },
  { min: -Infinity, max: -80, label: '差', color: '#dc2626' }
]

/** WiFi 图例（信号强到弱）。 */
export function wifiLegend(): WifiLegendItem[] {
  return WIFI_BANDS.map((band) => ({
    minDbm: band.min,
    maxDbm: band.max,
    label: band.label,
    color: band.color
  }))
}

/** 按 RSSI 取色带颜色。 */
export function wifiColor(dbm: number): string {
  for (const band of WIFI_BANDS) {
    if (dbm > band.min && dbm <= band.max) return band.color
  }
  if (dbm <= -80) return WIFI_BANDS[WIFI_BANDS.length - 1].color
  return WIFI_BANDS[0].color
}
