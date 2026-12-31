/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 画布叠加层绘制（前端渲染层）
 *
 * 只负责把内核产出的网格结果画到设计器底图之上：
 * - 照度 / WiFi 色带按内核 colorScale 取色；
 * - 不达标房间画红框；
 * - 尺寸标注文案（米 / 像素）。
 *
 * 计算逻辑在内核 analysis/ 目录，本文件不做任何物理计算。
 */
import { illuminanceColor, wifiColor } from './analysis/colorScale'
import { roomRect } from './analysis/geometry'
import type { AnalysisRoom } from './analysis/types'

/** 网格结果（照度 IlluminanceGrid / WiFi WifiGrid 结构兼容） */
export interface ChartGrid {
  cols: number
  rows: number
  x0: number
  y0: number
  stepPx: number
  values: number[]
  thresholds?: number[]
}

/** 色带填充透明度：底图户型线稿不能被盖住 */
const CELL_ALPHA = 0.55

/** 不达标红框颜色 */
const FRAME_COLOR = '#dc2626'

/** 画网格色带。invalid 表示「不在房间内」的哨兵值，跳过不填。 */
export function drawHeatmap(
  ctx: CanvasRenderingContext2D,
  grid: ChartGrid,
  kind: 'illuminance' | 'wifi',
  invalid: number
) {
  if (!grid || !grid.cols || !grid.rows) return
  const colorOf = kind === 'illuminance' ? illuminanceColor : wifiColor
  ctx.save()
  ctx.globalAlpha = CELL_ALPHA
  for (let r = 0; r < grid.rows; r += 1) {
    for (let c = 0; c < grid.cols; c += 1) {
      const idx = r * grid.cols + c
      const v = grid.values[idx]
      if (v == null || !Number.isFinite(v) || v === invalid) continue
      ctx.fillStyle = colorOf(v)
      ctx.fillRect(grid.x0 + c * grid.stepPx, grid.y0 + r * grid.stepPx, grid.stepPx, grid.stepPx)
    }
  }
  ctx.restore()
}

/** 给不达标房间画红框（按房间轮廓外接矩形）。 */
export function drawNonCompliantFrames(
  ctx: CanvasRenderingContext2D,
  rooms: AnalysisRoom[],
  failingRoomIds: Set<string>
) {
  if (!failingRoomIds.size) return
  ctx.save()
  ctx.strokeStyle = FRAME_COLOR
  ctx.lineWidth = 2
  ctx.setLineDash([6, 4])
  for (const room of rooms) {
    if (!room.id || !failingRoomIds.has(String(room.id))) continue
    const rect = roomRect(room)
    if (!rect) continue
    ctx.strokeRect(rect.x - 2, rect.y - 2, rect.w + 4, rect.h + 4)
  }
  ctx.restore()
}

/** 标注长度文案：有比例尺给米（两位小数），否则给像素。 */
export function formatDimension(px: number, scaleRatio?: number | null): string {
  if (scaleRatio && Number(scaleRatio) > 0) {
    return `${(px / Number(scaleRatio)).toFixed(2)} m`
  }
  return `${Math.round(px)} px`
}
