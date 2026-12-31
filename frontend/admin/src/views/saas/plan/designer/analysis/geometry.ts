/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 公共几何工具
 *
 * 坐标系：户型图原图像素。米制换算由内核按 scaleRatio 统一处理，
 * 本文件只做纯几何判定，不读比例尺。
 */

import type { AnalysisRoom, AnalysisWall } from './types'

export interface Point {
  x: number
  y: number
}

/** 线段求交：返回交点参数 t（沿 a→b）、u（沿 c→d）；无正规相交返回 null。 */
export interface SegmentHit {
  t: number
  u: number
}

/** 数值健壮化：非有限数按 0 处理。 */
export function finite(n: number | null | undefined, fallback = 0): number {
  return Number.isFinite(n as number) ? (n as number) : fallback
}

/** 矩形房间的像素包围盒；几何无效返回 null。 */
export function roomRect(room: AnalysisRoom): { x: number; y: number; w: number; h: number } | null {
  const x = finite(room.rectX)
  const y = finite(room.rectY)
  const w = finite(room.rectW)
  const h = finite(room.rectH)
  if (w > 0 && h > 0) return { x, y, w, h }
  return null
}

/** 多边形面积（鞋带公式，绝对值）；顶点不足 3 返回 0。 */
export function polygonAreaPx(points: Point[] | null | undefined): number {
  if (!points || points.length < 3) return 0
  let sum = 0
  for (let i = 0; i < points.length; i += 1) {
    const a = points[i]
    const b = points[(i + 1) % points.length]
    sum += a.x * b.y - b.x * a.y
  }
  return Math.abs(sum) / 2
}

/** 房间几何面积（像素²）；矩形/多边形都无效返回 null。 */
export function roomAreaPx(room: AnalysisRoom): number | null {
  const rect = roomRect(room)
  if (rect) return rect.w * rect.h
  const poly = polygonAreaPx(room.polygon)
  return poly > 0 ? poly : null
}

/** 射线法：点是否在多边形内。 */
export function pointInPolygon(x: number, y: number, points: Point[] | null | undefined): boolean {
  if (!points || points.length < 3) return false
  let inside = false
  for (let i = 0, j = points.length - 1; i < points.length; j = i, i += 1) {
    const a = points[i]
    const b = points[j]
    const intersects =
      a.y > y !== b.y > y && x < ((b.x - a.x) * (y - a.y)) / (b.y - a.y) + a.x
    if (intersects) inside = !inside
  }
  return inside
}

/** 点是否落在房间内（矩形优先，其次多边形）。 */
export function pointInRoom(room: AnalysisRoom, x: number, y: number): boolean {
  const rect = roomRect(room)
  if (rect) {
    return x >= rect.x && x <= rect.x + rect.w && y >= rect.y && y <= rect.y + rect.h
  }
  return pointInPolygon(x, y, room.polygon)
}

/** 在房间列表中找到包含该点的第一个房间（按输入顺序）；未命中返回 null。 */
export function pointInRooms(rooms: AnalysisRoom[], x: number, y: number): AnalysisRoom | null {
  for (const room of rooms) {
    if (pointInRoom(room, x, y)) return room
  }
  return null
}

/** 墙段两端点。 */
export function wallEndpoints(wall: AnalysisWall): { x1: number; y1: number; x2: number; y2: number } {
  return { x1: finite(wall.x1), y1: finite(wall.y1), x2: finite(wall.x2), y2: finite(wall.y2) }
}

/** 墙段长度（像素）。 */
export function wallLengthPx(wall: AnalysisWall): number {
  const { x1, y1, x2, y2 } = wallEndpoints(wall)
  return Math.hypot(x2 - x1, y2 - y1)
}

const EPS = 1e-12

/**
 * 线段 ab 与 cd 求交。
 * 遮挡判定口径：t ∈ (0, 1) 严格排除端点接触；u ∈ [0, 1] 允许交点落在墙段端点。
 * 共线/平行返回 null。
 */
export function segmentIntersect(
  ax: number,
  ay: number,
  bx: number,
  by: number,
  cx: number,
  cy: number,
  dx: number,
  dy: number
): SegmentHit | null {
  const rx = bx - ax
  const ry = by - ay
  const sx = dx - cx
  const sy = dy - cy
  const denom = rx * sy - ry * sx
  if (Math.abs(denom) < EPS) return null
  const t = ((cx - ax) * sy - (cy - ay) * sx) / denom
  const u = ((cx - ax) * ry - (cy - ay) * rx) / denom
  if (t > 0 && t < 1 && u >= 0 && u <= 1) return { t, u }
  return null
}

/** 房间列表的像素包围盒；无有效几何返回 null。 */
export function roomsBbox(rooms: AnalysisRoom[]): { x0: number; y0: number; w: number; h: number } | null {
  let minX = Infinity
  let minY = Infinity
  let maxX = -Infinity
  let maxY = -Infinity
  let found = false
  for (const room of rooms) {
    const rect = roomRect(room)
    if (rect) {
      found = true
      minX = Math.min(minX, rect.x)
      minY = Math.min(minY, rect.y)
      maxX = Math.max(maxX, rect.x + rect.w)
      maxY = Math.max(maxY, rect.y + rect.h)
      continue
    }
    const poly = room.polygon
    if (poly && poly.length >= 3) {
      found = true
      for (const p of poly) {
        minX = Math.min(minX, p.x)
        minY = Math.min(minY, p.y)
        maxX = Math.max(maxX, p.x)
        maxY = Math.max(maxY, p.y)
      }
    }
  }
  if (!found) return null
  return { x0: minX, y0: minY, w: maxX - minX, h: maxY - minY }
}
