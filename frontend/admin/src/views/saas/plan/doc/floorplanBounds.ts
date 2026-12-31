/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 户型画布的可视范围（包围盒）
 *
 * <p>为什么需要一个共用函数：户型页有两条渲染路径 ——
 * 有装修渲染图时直接放 `<img>`，没有时用 SVG 按房间矩形现画。
 * 两条路径都要在图上叠点位，而点位的坐标是**原图像素**。
 *
 * <p>SVG 路径会裁到房间包围盒（不裁的话房间只占图幅中间一块，右下一大片底色），
 * 一旦裁了，坐标系就和原图不一致了 —— 点位用原图坐标算百分比会整体偏移。
 * 所以包围盒必须由同一个函数算，渲染器和点位层都用它换算。
 *
 * <p>渲染图路径的包围盒就是整张图（`0, 0, imageWidth, imageHeight`），
 * 因为图本身已经裁好、四周没有多余边距。
 */

export interface PlanBounds {
  x: number
  y: number
  w: number
  h: number
}

/** 房间矩形的最小字段（只要求这四项，不绑定具体 VO 类型） */
export interface RoomRectLike {
  rectX?: number | string | null
  rectY?: number | string | null
  rectW?: number | string | null
  rectH?: number | string | null
}

const num = (v: unknown) => (v == null || v === '' ? 0 : Number(v))

/**
 * 整张图的范围（渲染图路径用）
 *
 * 宽度/高度缺失时给 1536×1024 —— 和线上渲染图的实际尺寸一致，
 * 兜底给个正方形反而会让点位整体错位。
 */
export const fullBounds = (imageWidth?: number | string | null, imageHeight?: number | string | null): PlanBounds => ({
  x: 0,
  y: 0,
  w: Math.max(1, num(imageWidth) || 1536),
  h: Math.max(1, num(imageHeight) || 1024)
})

/**
 * 房间包围盒（SVG 路径用）
 *
 * 留白按墙厚算：外圈要能看见墙体，贴边裁会让墙只剩一半。
 * 没有任何有效房间时退回整张图 —— 否则 viewBox 是 0×0，SVG 直接不显示。
 */
export const computeBounds = (
  rooms: RoomRectLike[],
  imageWidth?: number | string | null,
  imageHeight?: number | string | null
): PlanBounds => {
  const valid = (rooms || []).filter((r) => num(r.rectW) > 0 && num(r.rectH) > 0)
  if (!valid.length) {
    return fullBounds(imageWidth, imageHeight)
  }

  let minX = Infinity
  let minY = Infinity
  let maxX = -Infinity
  let maxY = -Infinity
  for (const r of valid) {
    const x = num(r.rectX)
    const y = num(r.rectY)
    minX = Math.min(minX, x)
    minY = Math.min(minY, y)
    maxX = Math.max(maxX, x + num(r.rectW))
    maxY = Math.max(maxY, y + num(r.rectH))
  }

  // 墙厚与渲染器保持一致（短边的 1/80），留白 = 两层墙厚 + 10
  const wall = Math.max(7, Math.round(Math.min(maxX - minX, maxY - minY) / 80))
  const pad = wall * 2 + 10
  return {
    x: minX - pad,
    y: minY - pad,
    w: maxX - minX + pad * 2,
    h: maxY - minY + pad * 2
  }
}

/**
 * 原图坐标 → 容器内百分比
 *
 * 返回 `{ left, top }`，直接给 `style` 用。超出 0~100% 说明点位在可视范围外
 * （房间矩形和点位数据对不上），调用方应能看出异常而不是默默画到框外。
 */
export const toPercent = (x: number | string | null, y: number | string | null, bounds: PlanBounds) => ({
  left: `${((num(x) - bounds.x) / bounds.w) * 100}%`,
  top: `${((num(y) - bounds.y) / bounds.h) * 100}%`
})
