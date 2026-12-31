/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 WiFi 内核单测（规格 B3 / B4 样例⑤）
 * 期望值手算：PL(d) = 20·log10(f) + N·log10(d) - 28（ITU-R P.1238 位置通用模型），2.4G N=28 / 5G N=30。
 */

import { describe, expect, it } from 'vitest'
import { computeWifi, pathLossDb, suggestApCount } from './wifi'
import type { AnalysisAp, AnalysisRoom, AnalysisWall, WifiInput } from './types'

const SCALE = 100

function floorplan(w = 500, h = 500) {
  return { id: 'f1', scaleRatio: SCALE, imageWidth: w, imageHeight: h, ceilingHeight: 2.8 }
}

function rectRoom(w = 500, h = 500): AnalysisRoom {
  return { id: 'r1', name: '客厅', shapeType: 1, rectX: 0, rectY: 0, rectW: w, rectH: h, areaSqm: (w * h) / SCALE / SCALE }
}

function ap(id: string, x: number, y: number, over: Partial<AnalysisAp> = {}): AnalysisAp {
  return { id, x, y, roomId: 'r1', band: '2.4', txPowerDbm: 20, channel: null, antennaGainDbi: 0, ...over }
}

function wifiInput(walls: AnalysisWall[], aps: AnalysisAp[], w = 500, h = 500): WifiInput {
  return { floorplan: floorplan(w, h), rooms: [rectRoom(w, h)], walls, aps }
}

describe('路径损耗模型（ITU-R P.1238-12）', () => {
  it('2.4G 1 m：PL = 20·log10(2400) - 28 ≈ 39.6042 dB', () => {
    expect(pathLossDb('2.4', 1)).toBeCloseTo(39.6042, 3)
  })

  it('5G 1 m：PL = 20·log10(5200) - 28 ≈ 46.3201 dB', () => {
    expect(pathLossDb('5', 1)).toBeCloseTo(46.3201, 3)
  })

  it('2.4G 2 m：PL = 20·log10(2400) - 28 + 28·log10(2) ≈ 48.0330 dB（N=28）', () => {
    expect(pathLossDb('2.4', 2)).toBeCloseTo(48.0330, 3)
  })

  it('2.4G 10 m：PL = 20·log10(2400) - 28 + 28 ≈ 67.6042 dB（物理合理区间 60–70 dB）', () => {
    expect(pathLossDb('2.4', 10)).toBeCloseTo(67.6042, 3)
  })

  it('距离下限取 1 m：d=0 不产生负损耗', () => {
    expect(pathLossDb('2.4', 0)).toBeCloseTo(pathLossDb('2.4', 1), 10)
  })
})

describe('墙 / 门窗衰减', () => {
  it('AP 正下方格点 RSSI = 20 - PL(1m) ≈ -19.6 dBm', () => {
    const result = computeWifi(wifiInput([], [ap('a1', 250, 250)]))
    const center = result.grid.values[5 * result.grid.cols + 5]
    expect(center).toBeCloseTo(-19.6, 1)
  })

  it('一堵 drywall（2.4G 3 dB）使路径 RSSI 下降约 3 dB', () => {
    const wall: AnalysisWall = { id: 'w1', x1: 250, y1: 100, x2: 250, y2: 400, material: 'drywall' }
    const withWall = computeWifi(wifiInput([wall], [ap('a1', 50, 250)]))
    const noWall = computeWifi(wifiInput([], [ap('a1', 50, 250)]))
    const idx = 5 * withWall.grid.cols + 9
    expect(withWall.grid.values[idx]).toBeLessThan(noWall.grid.values[idx])
    expect(noWall.grid.values[idx] - withWall.grid.values[idx]).toBeCloseTo(3, 1)
  })

  it('开门 0 衰减；关木门按 wood_door 4 dB（2.4G）', () => {
    const openDoor: AnalysisWall = {
      id: 'w1', x1: 250, y1: 100, x2: 250, y2: 400,
      openings: [{ openingType: 1, offsetRatio: 0.5, widthPx: 100, open: true, deviceId: 1 }]
    }
    const closedDoor: AnalysisWall = {
      id: 'w1', x1: 250, y1: 100, x2: 250, y2: 400,
      openings: [{ openingType: 1, offsetRatio: 0.5, widthPx: 100, material: 'wood_door', manualState: 0 }]
    }
    const open = computeWifi(wifiInput([openDoor], [ap('a1', 50, 250)]))
    const closed = computeWifi(wifiInput([closedDoor], [ap('a1', 50, 250)]))
    const idx = 5 * open.grid.cols + 9
    expect(open.grid.values[idx]).toBeCloseTo(closed.grid.values[idx] + 4, 1)
  })
})

describe('信道贪心分配与冲突', () => {
  it('3 台 2.4G 远距离 AP → 非重叠信道 1/6/11，无冲突', () => {
    const result = computeWifi(
      wifiInput(
        [],
        [ap('a1', 100, 100), ap('a2', 1600, 100), ap('a3', 100, 1600)],
        2000,
        2000
      )
    )
    const channels = result.channelPlan.map((c) => c.recommendedChannel)
    expect(channels).toEqual([1, 6, 11])
    expect(result.channelPlan.every((c) => !c.conflict)).toBe(true)
  })

  it('近距离同信道 → 冲突标记为 true', () => {
    const result = computeWifi(
      wifiInput(
        [],
        [
          ap('a1', 100, 100, { channel: 1 }),
          ap('a2', 200, 100, { channel: 1 })
        ],
        2000,
        2000
      )
    )
    expect(result.channelPlan[0].conflict).toBe(true)
    expect(result.channelPlan[1].conflict).toBe(true)
  })
})

describe('覆盖率与 AP 数建议', () => {
  it('无 AP：建议按 60㎡/AP 取 base', () => {
    const r = suggestApCount(120, 0, 0)
    expect(r.recommended).toBe(2)
    expect(r.reason).toContain('60㎡/AP')
  })

  it('覆盖率 82.5% < 95%：补充 1 台', () => {
    const r = suggestApCount(120, 1, 0.825)
    expect(r.recommended).toBe(2)
    expect(r.reason).toContain('补充 1 台')
  })

  it('覆盖率 98%：维持当前台数', () => {
    const r = suggestApCount(120, 1, 0.98)
    expect(r.recommended).toBe(1)
  })

  it('整体统计字段齐全：覆盖率 / 良好占比 / 弱区面积', () => {
    const result = computeWifi(wifiInput([], [ap('a1', 250, 250)]))
    expect(result.stats.coveragePct).toBeGreaterThanOrEqual(0)
    expect(result.stats.coveragePct).toBeLessThanOrEqual(1)
    expect(result.stats.goodPct).toBeGreaterThanOrEqual(0)
    expect(result.stats.weakAreaSqm).toBeGreaterThanOrEqual(0)
    expect(Array.isArray(result.weakRooms)).toBe(true)
  })

  it('比例尺无效 → 空结果且图例保留', () => {
    const result = computeWifi({ floorplan: { id: 'f1', scaleRatio: 0 }, rooms: [], walls: [], aps: [] })
    expect(result.stats.cells).toBe(0)
    expect(result.legend.length).toBeGreaterThan(0)
  })
})
