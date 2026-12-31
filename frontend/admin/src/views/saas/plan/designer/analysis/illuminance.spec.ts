/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 照度内核单测（规格 B2 / B4 样例①②③④）
 * 期望值全部手算：h = 2.8 - 0.75 = 2.05 m，MF = 0.8，Φ = 800 lm。
 */

import { describe, expect, it } from 'vitest'
import {
  computeIlluminance,
  pointLightLx,
  isLineBlocked
} from './illuminance'
import { matchStandard } from './standards'
import type { AnalysisLight, AnalysisRoom, AnalysisWall, IlluminanceInput } from './types'

const SCALE = 100 // 1 m = 100 px
const H = 2.05
const MF = 0.8

function baseFloorplan() {
  return {
    id: 'f1',
    scaleRatio: SCALE,
    imageWidth: 500,
    imageHeight: 500,
    ceilingHeight: 2.8
  }
}

function rectRoom(): AnalysisRoom {
  return {
    id: 'r1',
    name: '客厅',
    shapeType: 1,
    rectX: 0,
    rectY: 0,
    rectW: 500,
    rectH: 500,
    areaSqm: 25
  }
}

function lamp(x: number, y: number, over: Partial<AnalysisLight> = {}): AnalysisLight {
  return { id: 'l1', x, y, roomId: 'r1', fluxLm: 800, powerW: 12, beamAngleDeg: 120, ...over }
}

function makeInput(walls: AnalysisWall[], lights: AnalysisLight[]): IlluminanceInput {
  return {
    floorplan: baseFloorplan(),
    rooms: [rectRoom()],
    walls,
    lights
  }
}

describe('照度公式（朗伯点光源 + 余弦修正）', () => {
  it('正下方 E = Φ·MF / (π·h²)，手算 48.4755 lx', () => {
    const e = pointLightLx(800, MF, H, 0, 0, 120)
    expect(e).toBeCloseTo(48.4755, 4)
  })

  it('偏移 r=1 m 处 E = Φ·MF·h² / (π·(r²+h²)²)，手算 31.6311 lx', () => {
    const e = pointLightLx(800, MF, H, 1, 0, 120)
    expect(e).toBeCloseTo(31.6311, 4)
  })

  it('光束角外截断：30° 全角、r=1 m 时为 0', () => {
    expect(pointLightLx(800, MF, H, 1, 0, 30)).toBe(0)
  })

  it('h<=0 不贡献照度', () => {
    expect(pointLightLx(800, MF, 0, 0, 0, 120)).toBe(0)
  })
})

describe('墙体 / 门窗遮挡（规格 B2 遮挡规则）', () => {
  const wall: AnalysisWall = { id: 'w1', x1: 250, y1: 100, x2: 250, y2: 400, material: 'brick' }

  it('实心墙遮挡：灯与格点连线穿墙，格点照度为 0', () => {
    const input = makeInput([wall], [lamp(12.5, 262.5)])
    const result = computeIlluminance(input)
    const target = result.grid.values[10 * result.grid.cols + 11]
    expect(target).toBe(0)
  })

  it('开门通过：门开 → 格点有照度（>0）', () => {
    const openDoor: AnalysisWall = {
      ...wall,
      openings: [{ openingType: 1, offsetRatio: 0.5, widthPx: 100, open: true, deviceId: 1 }]
    }
    const input = makeInput([openDoor], [lamp(12.5, 262.5)])
    const result = computeIlluminance(input)
    const target = result.grid.values[10 * result.grid.cols + 11]
    expect(target).toBeGreaterThan(0)
  })

  it('门关遮挡：手动状态 0 → 格点照度为 0', () => {
    const closedDoor: AnalysisWall = {
      ...wall,
      openings: [{ openingType: 1, offsetRatio: 0.5, widthPx: 100, manualState: 0 }]
    }
    const input = makeInput([closedDoor], [lamp(12.5, 262.5)])
    const result = computeIlluminance(input)
    const target = result.grid.values[10 * result.grid.cols + 11]
    expect(target).toBe(0)
  })

  it('窗遮挡：室内灯不借窗穿墙', () => {
    const windowWall: AnalysisWall = {
      ...wall,
      openings: [{ openingType: 2, offsetRatio: 0.5, widthPx: 100, material: 'glass' }]
    }
    const input = makeInput([windowWall], [lamp(12.5, 262.5)])
    const result = computeIlluminance(input)
    const target = result.grid.values[10 * result.grid.cols + 11]
    expect(target).toBe(0)
  })

  it('矮墙：射线交点高度 1.775 m > 墙顶 1.2 m → 不遮挡', () => {
    const lowWall: AnalysisWall = { ...wall, heightM: 1.2 }
    expect(
      isLineBlocked([lowWall], 12.5, 262.5, 487.5, 262.5, 2.8, 0.75)
    ).toBe(false)
  })

  it('满高墙：交点在墙身内 → 遮挡', () => {
    expect(isLineBlocked([wall], 12.5, 262.5, 487.5, 262.5, 2.8, 0.75)).toBe(true)
  })
})

describe('网格与统计', () => {
  it('单灯正下方格点照度 ≈ 48.5 lx（1 位小数）', () => {
    const input = makeInput([], [lamp(262.5, 262.5)])
    const result = computeIlluminance(input)
    const center = result.grid.values[10 * result.grid.cols + 10]
    expect(center).toBeCloseTo(48.5, 1)
  })

  it('多灯叠加：两盏灯各偏 0.1 m，中心格点为双灯之和', () => {
    const input = makeInput(
      [],
      [lamp(262.5, 252.5), lamp(262.5, 272.5, { id: 'l2' })]
    )
    const result = computeIlluminance(input)
    const center = result.grid.values[10 * result.grid.cols + 10]
    // 单灯 d2=0.01+4.2025=4.2125；两盏叠加约 96.5 lx
    expect(center).toBeCloseTo(96.5, 1)
  })

  it('比例尺无效 → 空结果，legend 仍生成，pass=false', () => {
    const input: IlluminanceInput = {
      floorplan: { id: 'f1', scaleRatio: 0 },
      rooms: [rectRoom()],
      walls: [],
      lights: [lamp(262.5, 262.5)]
    }
    const result = computeIlluminance(input)
    expect(result.stats.pass).toBe(false)
    expect(result.stats.cells).toBe(0)
    expect(result.legend.length).toBeGreaterThan(0)
    expect(result.thresholdNote).toContain('比例尺')
  })

  it('无房间时回退整幅外框，按 other 标准判定', () => {
    const input: IlluminanceInput = {
      floorplan: baseFloorplan(),
      rooms: [],
      walls: [],
      lights: [lamp(262.5, 262.5)]
    }
    const result = computeIlluminance(input)
    expect(result.rooms.length).toBe(1)
    expect(result.rooms[0].roomType).toBe('other')
  })
})

describe('标准匹配（GB 50034-2013 参考值）', () => {
  it('roomType 命中优先于房间名', () => {
    expect(matchStandard('卧室', 'study').key).toBe('study')
  })

  it('房间名关键词匹配：书房 / 厨房 / 卫生间 / 阳台 / 走道', () => {
    expect(matchStandard('书房').key).toBe('study')
    expect(matchStandard('厨房').key).toBe('kitchen')
    expect(matchStandard('浴室').key).toBe('bathroom')
    expect(matchStandard('露台').key).toBe('balcony')
    expect(matchStandard('玄关').key).toBe('corridor')
  })

  it('未命中回退 other（100 lx / U0 0.40 / LPD 6.5）', () => {
    const std = matchStandard('杂物间')
    expect(std.lx).toBe(100)
    expect(std.u0).toBe(0.4)
    expect(std.lpdLimit).toBe(6.5)
  })
})
