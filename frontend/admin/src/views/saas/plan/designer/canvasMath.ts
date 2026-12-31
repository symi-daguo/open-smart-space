/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 画布坐标换算（纯函数，不碰 DOM —— DOM 取 rect 的事留给组件）
 *
 * ------------------------------------------------------------------
 * 一、画布结构
 * ------------------------------------------------------------------
 *   .viewport  overflow:hidden，屏幕坐标的原点（getBoundingClientRect 的左上角）
 *     .stage   width/height = 原图像素尺寸
 *              transform: translate(panX, panY) scale(zoom)
 *              transform-origin: 0 0
 *       <img> 底图（原图尺寸，不做额外缩放）
 *       <svg> 房间轮廓覆盖层（viewBox 与原图一致）
 *       <div> 点位（left/top = 原图坐标，内部再用 scale(1/zoom) 抵消视觉缩放）
 *
 * ------------------------------------------------------------------
 * 二、变换公式（全画布只有这一个公式，务必记牢）
 * ------------------------------------------------------------------
 * 因为 transform-origin 固定在 0 0、且 translate 写在 scale **左边**，
 * stage 内任意一点 image(x, y) 到屏幕（相对 viewport 左上角）恒为：
 *
 *     screenX = panX + zoom * imageX          ...(1)
 *     screenY = panY + zoom * imageY          ...(2)
 *
 * 逆变换 —— screenToImage() 用的就是它：
 *
 *     imageX = (screenX - panX) / zoom        ...(3)
 *     imageY = (screenY - panY) / zoom        ...(4)
 *
 * 为什么 translate 必须写在 scale 左边：写反了等式会变成
 * screen = zoom * (pan + image)，平移量被缩放放大，拖 10px 会跑 100px，
 * 且 zoom 越小越严重（0.2 倍时几乎拖不动）。
 *
 * ------------------------------------------------------------------
 * 三、缩放中心不为 0 时为什么不偏
 * ------------------------------------------------------------------
 * 缩放时保持「鼠标下的那个图片点不动」，而不是把 pan 按比例缩放：
 *
 *     ① 用旧 zoom 把鼠标位置换算成图片坐标 p：
 *          p = (anchor - pan) / zoom
 *     ② 缩放后要求同一个 p 仍然落在 anchor：
 *          anchor = pan' + zoom' * p
 *     ③ 反解 pan'：
 *          pan' = anchor - zoom' * p
 *
 * 式③ 对任意 anchor 都成立（包括 anchor 远离原点的右下角），因为它是由等式(1)(2)
 * 直接反解的，没有任何近似。常见错误写法 `pan += (1 - zoom'/zoom) * anchor`
 * 只在 transform-origin 恰好就是 anchor 时才等价，所以那种写法在右下角缩放会明显偏移。
 */

export interface Pan {
  x: number
  y: number
}

export interface Point {
  x: number
  y: number
}

export const ZOOM_MIN = 0.2
export const ZOOM_MAX = 4

export const clampZoom = (zoom: number) => Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, zoom))

/**
 * 屏幕坐标 → 图片坐标（式 3 / 4）
 *
 * @param screenX 相对 viewport 左上角的 x（= clientX - rect.left）
 * @param screenY 相对 viewport 左上角的 y（= clientY - rect.top）
 * @param pan     当前平移量
 * @param zoom    当前缩放倍数
 */
export function screenToImage(screenX: number, screenY: number, pan: Pan, zoom: number): Point {
  return {
    x: (screenX - pan.x) / zoom,
    y: (screenY - pan.y) / zoom
  }
}

/** 图片坐标 → 屏幕坐标（式 1 / 2），画浮层提示时用 */
export function imageToScreen(imageX: number, imageY: number, pan: Pan, zoom: number): Point {
  return {
    x: pan.x + zoom * imageX,
    y: pan.y + zoom * imageY
  }
}

/**
 * 以屏幕上某个点为锚点缩放，返回新的 pan（式 3 的推导见文件头第三节）
 *
 * @param anchor      锚点的屏幕坐标（相对 viewport 左上角，通常是鼠标位置）
 * @param imagePoint  缩放前锚点对应的图片坐标
 * @param nextZoom    缩放后的倍数（调用方负责 clampZoom）
 */
export function panForZoomAnchor(anchor: Point, imagePoint: Point, nextZoom: number): Pan {
  return {
    x: anchor.x - nextZoom * imagePoint.x,
    y: anchor.y - nextZoom * imagePoint.y
  }
}

/** 保留 1 位小数：原图像素级别再高的精度对渲染没意义，入库也统一 round 到 2 位 */
export const roundCoord = (v: number) => Math.round(v * 10) / 10

/** 矩形归一化：拖拽方向任意，最终要得到正的宽高 */
export function normalizeRect(a: Point, b: Point) {
  return {
    x: roundCoord(Math.min(a.x, b.x)),
    y: roundCoord(Math.min(a.y, b.y)),
    w: roundCoord(Math.abs(a.x - b.x)),
    h: roundCoord(Math.abs(a.y - b.y))
  }
}

/**
 * 多边形面积（Shoelace 公式），单位是「像素²」
 *
 * 除以 scale_ratio² 得到平方米：面积 = px² / (px/米)² = 米²。
 * 比例尺未标定时返回 null，不要拿像素面积冒充平方米。
 */
export function polygonAreaPx(points: Point[]): number | null {
  if (!points || points.length < 3) {
    return null
  }
  let sum = 0
  for (let i = 0; i < points.length; i++) {
    const p = points[i]
    const q = points[(i + 1) % points.length]
    sum += p.x * q.y - q.x * p.y
  }
  return Math.abs(sum) / 2
}

/** 像素² → 平方米；比例尺为空时返回 null（未标定就不假装知道面积） */
export function toSquareMeters(areaPx: number | null, scaleRatio?: number | null): number | null {
  if (areaPx == null || !scaleRatio || scaleRatio <= 0) {
    return null
  }
  return Math.round((areaPx / (scaleRatio * scaleRatio)) * 100) / 100
}
