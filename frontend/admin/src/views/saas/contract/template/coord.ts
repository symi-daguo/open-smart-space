/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 标注坐标换算
 *
 * 屏幕坐标（左上角原点）→ 存库坐标（百分比）→ 盖章/渲染坐标（PDF 点，左下角原点）。
 *
 * 为什么中间要加一层百分比：
 *   标注底图是一张 <img>，它的显示宽高随布局变；PDF 页面尺寸前端也拿不到
 *   （upload-pdf 只返回 url / pageCount）。存绝对像素必错，存百分比则与
 *   「底图显示多大」「PDF 页多宽」都无关，后端按比例套即可。
 */

export interface PctRect {
  x: number
  y: number
  w: number
  h: number
}

export interface PdfRect {
  x: number
  y: number
  w: number
  h: number
}

/** A4 纵向，单位 PDF 点（72 dpi）：595.28 × 841.89 */
export const A4_PORTRAIT = { width: 595.28, height: 841.89 }

/** 小于这个宽度（百分比）视为误触，不生成字段 —— 一个 0.5% 的框在 PDF 上盖不住字 */
export const MIN_BOX_PCT = 0.8

export const clampPct = (v: number) => Math.min(100, Math.max(0, v))

/** 拖拽的起点/终点（百分比）→ 归一化矩形；往左上拖也不会得到负宽高 */
export const pointsToRect = (
  start: { x: number; y: number },
  end: { x: number; y: number }
): PctRect => {
  const x = clampPct(Math.min(start.x, end.x))
  const y = clampPct(Math.min(start.y, end.y))
  const x2 = clampPct(Math.max(start.x, end.x))
  const y2 = clampPct(Math.max(start.y, end.y))
  return { x, y, w: x2 - x, h: y2 - y }
}

/**
 * 百分比矩形 → PDF 点矩形
 *
 * 关键在 Y：屏幕左上角原点、向下为正；PDF 左下角原点、向上为正。
 * 框的「上边缘」在屏幕上是 yPct，换算成 PDF 就是该点距页面顶部的距离 (yPct/100)*pageH，
 * 而 PDF 里要的是「下边缘」到页面底部的距离，所以：
 *   pdfY = pageH - (yPct/100)*pageH - h
 * 少减一个 h 就会整块上移一个框高，盖到正文上。
 */
export const pctToPdfRect = (rect: PctRect, pageW: number, pageH: number): PdfRect => {
  const w = (rect.w / 100) * pageW
  const h = (rect.h / 100) * pageH
  const x = (rect.x / 100) * pageW
  const y = pageH - (rect.y / 100) * pageH - h
  return { x: round2(x), y: round2(y), w: round2(w), h: round2(h) }
}

const round2 = (n: number) => Math.round(n * 100) / 100

export const formatPt = (rect: PdfRect) =>
  `${rect.x}, ${rect.y} · ${rect.w}×${rect.h}pt`
